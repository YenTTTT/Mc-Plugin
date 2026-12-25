package com.customrpg.items.weapon;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.*;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WeaponCatalogTest {
    private static final List<String> PROMISED = List.of(("star_sword star_axe star_greatsword star_scythe star_spear star_staff star_bow star_musket lookout_dagger honey_ladle black_flag mist_fang ring_staff split_banner "
            + "foreman_pick bog_lantern_staff oath_scythe siege_crossbow mane_claw scorch_maul crucible_ladle tax_sword colonel_sabre usher_scepter gate_greatsword hollow_sword millstone_hammer rotheart_bow thirteenth_branch "
            + "bell_hammer clapper_spear confession_scythe tomb_key_sword champion_greataxe crowd_roar weeping_greatsword crucible_staff truce_sword three_army_bow crown_of_none lamp_of_thirteen gun_scout gun_dwarf gun_bell "
            + "gun_ember gun_siege gun_silent moon_scythe moon_greatsword star_iron_axe star_iron_staff false_flag_spear mask_bow golden_feather egg_cannon relic_halfling relic_human relic_elf relic_angel relic_dwarf relic_golem "
            + "relic_dark_elf relic_undead relic_beast relic_orc relic_dragon relic_demon relic_nameless").split(" "));
    @TempDir Path folder;

    private static CustomRPG plugin() { CustomRPG plugin = mock(CustomRPG.class); when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger()); return plugin; }
    private static String text(WeaponData weapon, int level) { return String.join("\n", WeaponText.lore(weapon, level).stream().map(PlainTextComponentSerializer.plainText()::serialize).toList()); }
    private WeaponCatalog read(String yaml) throws Exception { Files.writeString(folder.resolve("mine.yml"), yaml); return WeaponCatalog.load(folder); }
    private static String sword(String id, String more) {
        return id + ":\n  name: 試劍\n  about: 一行。\n  category: sword\n  level: 10\n  rarity: rare\n  material: iron_sword\n  theme: {color: '#112233', accent: '#445566', block: stone}\n  source: 測試\n" + more;
    }

    @Test void everyPromisedWeaponLoadsWithoutAProblem() throws Exception {
        var bundled = WeaponCatalog.load(Path.of(getClass().getClassLoader().getResource("config/weapons/star.yml").toURI()).getParent());
        assertEquals(List.of(), bundled.problems());
        assertEquals(new TreeSet<>(PROMISED), new TreeSet<>(bundled.weapons().keySet()));
        Set<String> names = new HashSet<>();
        for (WeaponData weapon : bundled.weapons().values()) {
            assertTrue(names.add(weapon.getDisplayName()), weapon.getDisplayName() + " is used twice");
            if (weapon.getCategory() == WeaponCategory.FIREARM) assertEquals(Material.CROSSBOW, weapon.getMaterial(), weapon.getKey());
        }
    }
    @Test void everyWeaponGivesWhatItFeedsOnAndOneMoreAndItsArtGrowsWithBoth() {
        WeaponManager weapons = Armoury.open(plugin()); Map<Stat, Integer> second = new EnumMap<>(Stat.class);
        for (String id : weapons.getWeaponKeys()) {
            WeaponData weapon = weapons.getWeaponData(id); var gives = List.copyOf(weapon.stats().keySet()); int[] points = weapon.stats().values().stream().mapToInt(Integer::intValue).toArray();
            assertEquals(2, gives.size(), id); assertEquals(BalanceItemRules.main(weapon.getCategory()), gives.getFirst(), id); assertTrue(points[0] >= 3 && points[1] >= 2 && points[0] > points[1], id + weapon.stats());
            second.merge(gives.getLast(), 1, Integer::sum); assertEquals(Scaling.of(gives.getFirst(), gives.getLast()), weapon.art().skill().scaling(), id);
            if (weapon.art().again() != null) assertEquals(weapon.art().skill().scaling(), weapon.art().again().scaling(), id);
            String text = text(weapon, 60); assertTrue(text.contains("拿在手上　" + gives.getFirst().label + " +" + points[0] + "　" + gives.getLast().label + " +" + points[1]), text);
            if (weapon.art().skill().power(1) > 0) assertTrue(text.contains("絕招看" + weapon.art().skill().scaling().label()), text);
        }
        assertEquals(EnumSet.allOf(Stat.class), second.keySet(), "every attribute is the second one of some weapon");
        assertTrue(second.values().stream().allMatch(times -> times >= 5), second.toString());
    }
    @Test void aWeaponOfTheOwnerMayChooseItsAttributes() throws Exception {
        var weapons = read(sword("plain", "") + sword("one", "  stats: magic\n") + sword("two", "  stats: [defense, vitality]\n") + sword("three", "  stats: [magic, spirit, agility]\n") + sword("typo", "  stats: [luck]\n") + sword("twice", "  stats: [magic, magic]\n"));
        assertEquals(Set.of("plain", "one", "two"), weapons.weapons().keySet()); assertEquals(3, weapons.problems().size(), weapons.problems().toString()); weapons.problems().forEach(problem -> assertTrue(problem.contains("stats"), problem));
        assertEquals(Map.of(Stat.STRENGTH, 6), weapons.weapons().get("plain").stats()); assertEquals(Map.of(Stat.MAGIC, 6), weapons.weapons().get("one").stats()); assertEquals(Map.of(Stat.DEFENSE, 6, Stat.VITALITY, 3), weapons.weapons().get("two").stats());
    }
    @Test void textsFitTheScreenAndShowTheNumbersOfTheFight() {
        WeaponManager weapons = Armoury.open(plugin());
        for (String id : weapons.getWeaponKeys()) {
            WeaponData weapon = weapons.getWeaponData(id);
            String text = text(weapon, 60);
            assertFalse(text.contains("{") || text.contains("[") || text.contains("null"), id + ": " + text);
            for (String line : text.split("\n")) assertTrue(Pieces.width(line) <= 60, id + " has a line that is too long: " + line);
            assertTrue(text.contains(Pieces.number(Math.round(InitialBalanceModel.weaponAttack(weapon.getMinLevel(), BalanceItemRules.weapon(weapon.getCategory())) * 10) / 10.0)), id);
            assertFalse(text.contains("級才揮得動"), id);
            assertEquals(weapon.getMinLevel() > 1, text(weapon, 1).contains("要到 " + weapon.getMinLevel() + " 級"), id);
            if (weapon.effect() != null) for (var key : weapon.effect().kind().keys)
                assertEquals(weapon.effect().has(key.name()) || !key.optional(), weapon.effect().has(key.name()), id);
        }
        assertTrue(text(weapons.getWeaponData("bell_hammer"), 60).replace("\n", "").contains("每第 13 下會響，周圍 5 格"));
        assertTrue(text(weapons.getWeaponData("relic_dragon"), 60).replace("\n", "").contains("3 秒內再燒掉 36% 傷害"));
    }
    @Test void everyTemplateOnlySpeaksOfNumbersItsKindHas() {
        for (EffectKind kind : EffectKind.values()) {
            Set<String> known = new HashSet<>(Set.of("prey"));
            kind.keys.forEach(key -> known.add(key.name()));
            assertTrue(known.containsAll(Pieces.keys(kind.text)), kind + " speaks of " + Pieces.keys(kind.text));
            for (var key : kind.keys) if (!key.name().equals("push")) assertTrue(Pieces.keys(kind.text).contains(key.name()), kind + " hides " + key.name());
        }
    }
    @Test void aBrokenWeaponIsReportedAloneWithItsPlaceAndReason() throws Exception {
        var catalog = read(sword("good", "") + sword("no_such_effect", "  effect: {type: wishes}\n") + sword("too_strong", "  effect: {type: echo, every: 4, power: 9}\n")
                + sword("typo", "  colour: red\n") + sword("BadName", "") + sword("silent_art", "  art: {type: dance, name: 舞, text: ['{steps} 步'], cooldown: 5, mana: 5, power: 1}\n"));
        assertEquals(Set.of("good"), catalog.weapons().keySet());
        assertEquals(5, catalog.problems().size());
        for (String part : List.of("no_such_effect，effect.type：不認識「wishes」", "too_strong，effect.power：9 超出範圍", "typo，colour：沒有這個欄位", "BadName，代號", "silent_art，art.text"))
            assertTrue(catalog.problems().stream().anyMatch(problem -> problem.startsWith("config/weapons/mine.yml 的 " + part)), part + " in " + catalog.problems());
    }
    @Test void oldWeaponsBecomeTheNearestOfTheirKindAndNeverARelic() {
        WeaponManager weapons = Armoury.open(plugin());
        List<WeaponData> all = weapons.getWeaponKeys().stream().map(weapons::getWeaponData).toList();
        var category = OldWeapons.replacement(Material.IRON_SWORD, List.of("✦ 史詩 | 雙手劍", "🔒 等級需求: 41"), all);
        assertEquals(WeaponCategory.TWO_HAND_SWORD, category.getCategory()); assertEquals("crowd_roar", category.getKey());
        var bySight = OldWeapons.replacement(Material.DIAMOND_HOE, List.of("基礎傷害: 20"), all);
        assertTrue(Set.of(WeaponCategory.SCYTHE, WeaponCategory.TWO_HAND_SCYTHE).contains(bySight.getCategory()), bySight.getKey());
        for (Material material : List.of(Material.IRON_SWORD, Material.BOW, Material.STICK, Material.PAPER)) for (int level : new int[]{1, 20, 60})
            assertTrue(OldWeapons.replacement(material, List.of("等級需求：" + level), all).getRarity().compareTo(WeaponRarity.EPIC) <= 0);
    }
    @Test void aMonsterIsJudgedByItsIdBeforeItsLooks() {
        assertTrue(Prey.PLANTS.matches("rotroot_walker", EntityType.HUSK)); assertFalse(Prey.UNDEAD.matches("rotroot_walker", EntityType.HUSK));
        assertTrue(Prey.UNDEAD.matches(null, EntityType.ZOMBIE)); assertFalse(Prey.SPIDERS.matches(null, EntityType.ZOMBIE));
    }
}
