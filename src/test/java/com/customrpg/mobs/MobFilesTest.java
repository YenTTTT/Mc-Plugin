package com.customrpg.mobs;

import com.customrpg.crown.CrownFiles;
import com.customrpg.mobs.MobKind.Tier;
import com.customrpg.testing.VanillaNames;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.meta.trim.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

/** The monster files of the jar, read the way the server reads them. */
class MobFilesTest {
    private final MobKinds kinds = TestKinds.bundled();

    @Test void everyFileLoadsWithoutAMistake() { assertEquals(List.of(), kinds.errors()); }
    @Test void exactlyTheAgreedMonstersExist() { assertEquals(WorldIds.monsters(), new TreeSet<>(kinds.ids())); }
    @Test void everyFileIsCopiedToTheServer() throws Exception {
        String list = Files.readString(Path.of("src/main/java/com/customrpg/managers/ConfigManager.java"));
        try (var files = Files.list(TestKinds.FOLDER)) {
            for (Path file : files.toList()) assertTrue(list.contains("\"config/mobs/" + file.getFileName() + "\""), file + " is not bundled");
        }
    }

    @Test void everyAreaOfTheMapHasItsMonstersAndOneElite() {
        assertEquals(CrownFiles.data().areas().keySet(), WorldIds.MONSTERS.keySet());
        WorldIds.MONSTERS.forEach((area, ids) -> {
            assertEquals(Set.copyOf(ids.subList(0, ids.size() - 1)), kinds.in(area, Tier.NORMAL).stream().map(MobKind::id).collect(Collectors.toSet()), area);
            assertEquals(List.of(ids.getLast()), kinds.in(area, Tier.ELITE).stream().map(MobKind::id).toList(), area);
        });
    }
    @Test void levelsFitTheStory() {
        var data = CrownFiles.data();
        WorldIds.MONSTERS.forEach((area, ids) -> {
            var band = data.areas().get(area).levels();
            for (MobKind kind : kinds.in(area, Tier.NORMAL)) assertTrue(kind.minLevel() >= band.min() && kind.maxLevel() <= band.max(), kind.id() + " does not fit " + band);
            MobKind elite = kinds.in(area, Tier.ELITE).getFirst();
            assertTrue(elite.minLevel() >= band.min() && elite.maxLevel() <= band.max() + 1, elite.id() + " does not fit " + band);
        });
        for (String id : WorldIds.BOSSES) {
            int level = data.bosses().get(id.substring("boss_".length())).level();
            assertTrue(kinds.get(id).minLevel() <= level && level <= kinds.get(id).maxLevel(), id + " must be able to be level " + level);
        }
        for (String id : WorldIds.EVENTS) {
            assertEquals(1, kinds.get(id).minLevel(), id);
            assertEquals(60, kinds.get(id).maxLevel(), id);
        }
    }
    @Test void storyBossesAreLeftToTheirFights() {
        Map<String, Double> health = Map.of("boss_mill", .55, "boss_tree", .7, "boss_mine", .8, "boss_crypt", .85, "boss_arena", .9, "boss_forge", 1.0, "boss_marshal", 1.0, "boss_nameless", 1.25);
        for (String id : WorldIds.BOSSES) {
            MobKind kind = kinds.get(id);
            assertEquals(Tier.BOSS, kind.tier(), id);
            assertTrue(kind.is("fight") && kind.areas().isEmpty() && kind.wild() == null, id);
            assertEquals(health.get(id), kind.stats().health(), id);
        }
    }

    /** The registry of the tests knows every name, so names are compared with what the game really has. */
    @Test void everyNameOfVanillaAndEveryItemIsReal() {
        Set<String> patterns = names(TrimPattern.class), materials = names(TrimMaterial.class);
        List<String> wrong = new ArrayList<>();
        for (MobKind kind : kinds.all()) {
            for (String sound : List.of(kind.voice().ambient(), kind.voice().hurt(), kind.voice().death()))
                if (!sound.isEmpty() && !VanillaNames.sounds().contains(sound)) wrong.add(kind.id() + " sound " + sound);
            for (var piece : kind.look().values()) {
                if (piece.trim().isEmpty()) continue;
                String[] trim = piece.trim().split("/");
                if (!patterns.contains(trim[0]) || !materials.contains(trim[1])) wrong.add(kind.id() + " trim " + piece.trim());
            }
            for (var drop : kind.drops()) {
                String ref = drop.ref(), id = ref.substring(ref.indexOf(':') + 1);
                boolean known = ref.startsWith("vanilla:") ? Material.matchMaterial(id) != null : WorldIds.ITEMS.contains(ref);
                if (!known) wrong.add(kind.id() + " drop " + ref);
            }
        }
        assertEquals(List.of(), wrong);
    }
    private static Set<String> names(Class<?> type) {
        return Arrays.stream(type.getFields()).filter(field -> field.getType() == type).map(field -> field.getName().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }
    @Test void aBodyNobodySeesWearsSomething() {
        for (MobKind kind : kinds.all()) if (kind.body().invisible())
            assertTrue(kind.look().containsKey(MobKind.Slot.CHEST) || kind.look().containsKey(MobKind.Slot.HEAD), kind.id() + " would be a floating sword");
    }
    /** What somebody summons or splits into has to exist. */
    @Test void abilitiesCallMonstersThatExist() {
        for (MobKind kind : kinds.all()) for (AbilitySpec ability : kind.abilities())
            if (ability.values().containsKey("kind")) assertNotNull(kinds.get(ability.text("kind", "")), kind.id() + " " + ability.type());
    }
    @Test void bodiesCanDoWhatTheirKindIsFor() {
        for (MobKind kind : kinds.all()) switch (kind.body().entity()) {
            case PILLAGER -> assertEquals("crossbow", kind.look().get(MobKind.Slot.HAND).item(), kind.id());
            case SLIME -> assertTrue(kind.body().size() >= 2, kind.id() + " is too small to hurt anybody");
            default -> {}
        }
    }

    @Test void oneBrokenEntryOrFileLeavesTheOthersAlone(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("good.yml"), """
                area: mill
                family: beast
                kinds:
                  rat: {name: 鼠, levels: [1, 2], body: {entity: silverfish}}
                  ghost: {name: 鬼, levels: [1, 2], body: {entity: nobody}}
                  typo: {name: 錯, levels: [1, 2], body: {entity: husk}, aera: mill}
                  tiny: {name: 小, levels: [1, 2], body: {entity: slime}}
                  sword: {name: 劍, levels: [1, 2], body: {entity: husk}, look: {hand: iron_swrod}}
                  weak: {name: 弱, levels: [1, 2], body: {entity: husk}, stats: {heath: .5}}
                  vague: {name: 糊, levels: [1, 2], body: {entity: husk}, stats: {health: half}}
                  slow: {name: 慢, levels: [1, 2], body: {entity: husk}, stats: {speed: -.1}}
                """);
        Files.writeString(folder.resolve("torn.yml"), "kinds:\n  rat: {name: 鼠\n");
        Files.writeString(folder.resolve("empty.yml"), "area: mill\n");
        MobKinds read = MobKinds.load(folder.toFile(), ability -> {});
        assertEquals(Set.of("rat", "slow"), read.ids());
        assertEquals(-.1, read.get("slow").stats().speed(), 1e-9);
        assertEquals(1, read.in("mill", Tier.NORMAL).getFirst().areas().get("mill"));
        String errors = String.join("\n", read.errors());
        for (String part : List.of("torn.yml：整個檔案讀不懂，裡面的怪物都沒有載入。第 3 行", "empty.yml：少了 kinds", "good.yml 的 ghost：body.entity：沒有「nobody」這種", "good.yml 的 typo：aera：沒有這個欄位",
                "good.yml 的 tiny：少了 body.size", "good.yml 的 sword：look：沒有「iron_swrod」這種物品", "good.yml 的 weak：stats.heath：沒有這個欄位。可以寫的是 damage、follow、health、knockback、speed", "good.yml 的 vague：stats.health 要寫數字，現在是「half」"))
            assertTrue(errors.contains(part), part + " is missing in\n" + errors);
        assertEquals(8, read.errors().size());
    }
    @Test void anAbilityThatItsOwnerRefusesIsAMistakeOfTheMonster() throws Exception {
        var file = new YamlConfiguration();
        file.loadFromString("kinds:\n  rat: {name: 鼠, family: beast, levels: [1, 2], body: {entity: silverfish}, abilities: [{type: sing, range: [0, 5]}]}\n");
        MobKinds read = MobKinds.read(Map.of("a.yml", file), ability -> { throw new IllegalArgumentException("沒有技能 " + ability.type()); });
        assertEquals(List.of("a.yml 的 rat：沒有技能 sing"), read.errors());
        assertNull(read.get("rat"));
    }
    @Test void healthAndDamageFollowLevelTierAndKind() {
        MobKind plain = TestKinds.kind("plain", ""), tough = TestKinds.kind("tough", "stats: {health: 1.5, damage: .5}"), boss = TestKinds.kind("big", "tier: boss\nstats: {health: .5}");
        assertEquals(plain.health(20, 1) * 1.5, tough.health(20, 1), 1e-9);
        assertEquals(plain.hit(20) * .5, tough.hit(20), 1e-9);
        assertTrue(plain.health(21, 1) > plain.health(20, 1) && boss.health(20, 1) > 5 * plain.health(20, 1));
        assertTrue(boss.health(20, 4) > 2 * boss.health(20, 1), "Bosses grow with the number of fighters");
        assertEquals(plain.health(20, 1), plain.health(20, 4), 1e-9);
    }
}
