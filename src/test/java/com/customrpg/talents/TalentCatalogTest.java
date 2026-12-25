package com.customrpg.talents;

import com.customrpg.players.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A typo in a branch file must be refused with the place where it is, never be guessed around. */
class TalentCatalogTest {
    private static final String GOOD = """
            branch: FIRE
            version: 1
            focus: BLAZE_POWDER
            signature: {name: 招牌, icon: FURNACE, lines: [一行]}
            talents:
              fire_a: {name: 甲, type: ACTIVE, kind: 投射, icon: BOOK, slot: 10, max-rank: 3, cooldown: 5, mana: 5, power: [1, 1.1, 1.2], text: [甲], values: {radius: 3, burn: [2, 3, 4]}}
              fire_b: {name: 乙, type: PASSIVE, icon: BOOK, slot: 11, max-rank: 2, points: 4, after: ['fire_a:2'], text: [乙]}
              fire_d: {name: 丁, type: PASSIVE, icon: BOOK, slot: 13, max-rank: 1, changes: fire_a, after: ['fire_a:3'], text: [丁]}
              fire_c: {name: 丙, type: ULTIMATE, kind: 爆發, icon: BOOK, slot: 12, max-rank: 1, cooldown: 90, mana: 60, power: 6, text: [丙], after: [fire_b]}
            """;
    private static TalentTree parse(String text) { return TalentCatalog.parse(TalentBranch.FIRE, yaml(text)); }
    private static YamlConfiguration yaml(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        assertDoesNotThrow(() -> yaml.loadFromString(text));
        return yaml;
    }
    private static void refused(String from, String to, String place) {
        assertTrue(GOOD.contains(from), from);
        var error = assertThrows(IllegalArgumentException.class, () -> parse(GOOD.replace(from, to)), to);
        assertTrue(error.getMessage().contains(place), error.getMessage());
    }
    @Test void aGoodFileIsReadCompletely() {
        TalentTree tree = parse(GOOD); Talent a = tree.talent("fire_a"), b = tree.talent("fire_b");
        assertEquals(4, tree.talents().size()); assertEquals(1.2, a.power(3)); assertEquals(3, a.value("radius", 1)); assertEquals(3, a.value("radius", 3)); assertEquals(4, a.value("burn", 3));
        assertEquals(4, b.needPoints()); assertEquals(new Talent.Prerequisite("fire_a", 2), b.after().getFirst()); assertEquals(1, tree.talent("fire_c").after().getFirst().rank());
        assertTrue(tree.talent("fire_d").variant()); assertEquals("fire_a", tree.talent("fire_d").changes()); assertFalse(a.variant()); assertFalse(b.variant());
    }
    @Test void aVariantNamesASkillThatComesBeforeIt() {
        refused("changes: fire_a", "changes: fire_x", "changes"); refused("changes: fire_a", "changes: fire_b", "changes"); refused("after: ['fire_a:3']", "after: [fire_b]", "after");
        refused("kind: 投射,", "kind: 投射, changes: fire_c,", "changes");
    }
    @Test void numbersAndWordsAreChecked() {
        refused("branch: FIRE", "branch: FROST", "branch"); refused("focus: BLAZE_POWDER", "focus: BLAZE_PODER", "focus"); refused("slot: 10", "slot: 4", "slot"); refused("slot: 11", "slot: 10", "slot");
        refused("cooldown: 90", "cooldown: ninety", "cooldown"); refused("cooldown: 90", "cooldown: .nan", "cooldown"); refused("mana: 60", "mana: -1", "mana"); refused("max-rank: 2", "max-rank: 9", "max-rank");
        refused("[1, 1.1, 1.2]", "[1, 1.1]", "power"); refused("burn: [2, 3, 4]", "burn: [2, x, 4]", "burn"); refused("type: PASSIVE", "type: PASIVE", "type"); refused("kind: 投射, ", "", "kind"); refused("kind: 投射", "kind: 投射一二三", "kind"); refused("type: PASSIVE", "type: PASSIVE, kind: 投射", "kind"); refused("text: [乙]", "text: []", "text");
        refused("name: 丙", "nmae: 丙", "nmae"); refused("points: 4", "points: 4, mana: 3", "mana"); refused("fire_a:", "Fire-A:", "Fire-A"); refused("signature: {", "sign: {", "signature");
    }
    @Test void aSkillMayAddTwoAttributes() {
        assertEquals(Scaling.BEST, parse(GOOD).talent("fire_a").scaling());
        assertEquals(Scaling.of(Stat.MAGIC, Stat.SPIRIT), parse(GOOD.replace("mana: 5,", "mana: 5, stats: [magic, spirit],")).talent("fire_a").scaling());
        refused("mana: 5,", "mana: 5, stats: [magic],", "stats"); refused("mana: 5,", "mana: 5, stats: [magic, magic],", "stats"); refused("mana: 5,", "mana: 5, stats: [magic, luck],", "luck");
        refused("mana: 5,", "mana: 5, stats: [vitality, defense],", "stats"); refused("mana: 5,", "mana: 5, stats: magic,", "stats"); refused("points: 4", "points: 4, stats: [magic, spirit]", "stats");
    }
    @Test void conditionsMustBeReachable() {
        refused("after: ['fire_a:2']", "after: ['fire_a:4']", "fire_b"); refused("after: ['fire_a:2']", "after: ['fire_x']", "fire_b"); refused("after: ['fire_a:2']", "after: ['fire_a:zwei']", "after");
        refused("after: ['fire_a:2']", "after: ['fire_c']", "繞成一圈");
    }
    @Test void skillsOutsideTheTreesUseTheSameFormat() {
        String text = "{name: 踏, icon: STONE, cooldown: 40, mana: 20, power: 0.9, text: [踏地], values: {radius: 4.5}}";
        Talent stomp = TalentCatalog.skill("golem", yaml("skill: " + text).getConfigurationSection("skill"));
        assertEquals(.9, stomp.power(1)); assertEquals(4.5, stomp.value("radius", 1)); assertEquals(1, stomp.maxRank()); assertEquals(TalentType.ACTIVE, stomp.type()); assertNull(stomp.branch());
        for (String wrong : new String[]{text.replace("mana: 20", "maan: 20"), text.replace("0.9", "[0.9, 1]"), text.replace("cooldown: 40", "cooldown: 0"), text.replace("STONE", "STOEN")})
            assertThrows(IllegalArgumentException.class, () -> TalentCatalog.skill("golem", yaml("skill: " + wrong).getConfigurationSection("skill")), wrong);
        Scaling usual = Scaling.of(Stat.STRENGTH, Stat.VITALITY); var section = yaml("skill: " + text + "\nother: " + text.replace("mana: 20", "mana: 20, stats: [agility, magic]"));
        assertEquals(Scaling.BEST, stomp.scaling()); assertEquals(usual, TalentCatalog.skill("golem", section.getConfigurationSection("skill"), usual).scaling());
        assertEquals(Scaling.of(Stat.AGILITY, Stat.MAGIC), TalentCatalog.skill("golem", section.getConfigurationSection("other"), usual).scaling(), "its own word counts more");
    }
}
