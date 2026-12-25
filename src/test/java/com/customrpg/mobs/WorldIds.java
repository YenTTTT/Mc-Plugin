package com.customrpg.mobs;

import java.util.*;
import java.util.stream.*;

/** The names everybody who builds this world relies on. Monsters and items are written by different hands, so the agreed list is what a drop is checked against. */
public final class WorldIds {
    private WorldIds() {}

    /** Area to its monsters; the last one is the elite. */
    public static final Map<String, List<String>> MONSTERS = new LinkedHashMap<>();
    static {
        area("training", "straw_dummy straw_captain");
        area("mill", "faceless_scout faceless_slinger mill_rat faceless_lookout");
        area("slime", "meadow_slime honey_slime slime_mayor");
        area("bandit", "bandit_cutter bandit_crossbow bandit_bomber bandit_quartermaster");
        area("spider", "mist_spider silk_spider mist_matriarch");
        area("tree", "rotroot_walker bark_spider spore_shaman ring_warden");
        area("north", "faceless_soldier_blue faceless_soldier_purple faceless_archer faceless_standard");
        area("mine", "faceless_miner cave_spider_deep bell_ghost faceless_foreman");
        area("bog", "bog_bones bog_drowned bog_lantern");
        area("crypt", "tomb_guard tomb_archer tomb_priest tomb_herald");
        area("west", "faceless_heavy_red faceless_heavy_purple faceless_crossbow faceless_siege");
        area("hunt", "molten_mane hollow_wolf molten_alpha");
        area("scorch", "scorch_slime scorch_walker scorch_heart");
        area("forge", "faceless_smith ember_remnant gold_weeper faceless_crucible");
        area("imp", "chasm_imp chasm_lurker chasm_taxman");
        area("treaty", "faceless_elite_blue faceless_elite_red faceless_elite_purple faceless_colonel");
        area("crown", "crown_echo crown_echo_archer crown_usher");
        area("nameless", "nameless_guard nameless_archer nameless_lamplighter nameless_gatekeeper");
    }
    public static final List<String> BOSSES = List.of("boss_mill", "boss_tree", "boss_mine", "boss_crypt", "boss_arena", "boss_forge", "boss_marshal", "boss_nameless");
    public static final List<String> EVENTS = List.of("blood_moon_thrall", "blood_moon_empowered", "blood_moon_elite", "meteor_parasite", "astral_crawler", "fallen_guardian", "meteor_elite", "meteor_core_guardian");
    /** Item references without those of vanilla and crafted gear. */
    public static final Set<String> ITEMS = new TreeSet<>();
    static {
        for (int tier = 1; tier <= 7; tier++) ITEMS.add("material:binding_t" + tier);
        essence("dawn", 1, 6);
        essence("deep", 3, 6);
        essence("ember", 4, 6);
        essence("nameless", 7, 7);
        add("material:", "core_mill core_tree core_mine core_crypt core_arena core_forge core_marshal core_nameless "
                + "faceless_scrap slime_gel mist_silk rotwood bell_shard bog_moss tomb_dust mane_ash scorch_shard weeping_gold imp_horn crown_dust");
        add("potion:", "health_crude mana_crude health_refined mana_refined health_elixir mana_elixir");
        add("weapon:", "star_sword star_axe star_greatsword star_scythe star_spear star_staff star_bow star_musket "
                + "lookout_dagger honey_ladle black_flag mist_fang ring_staff split_banner foreman_pick bog_lantern_staff oath_scythe siege_crossbow mane_claw scorch_maul crucible_ladle tax_sword colonel_sabre usher_scepter gate_greatsword "
                + "hollow_sword millstone_hammer rotheart_bow thirteenth_branch bell_hammer clapper_spear confession_scythe tomb_key_sword champion_greataxe crowd_roar weeping_greatsword crucible_staff truce_sword three_army_bow crown_of_none lamp_of_thirteen "
                + "gun_scout gun_dwarf gun_bell gun_ember gun_siege gun_silent moon_scythe moon_greatsword star_iron_axe star_iron_staff false_flag_spear mask_bow golden_feather egg_cannon "
                + "relic_halfling relic_human relic_elf relic_angel relic_dwarf relic_golem relic_dark_elf relic_undead relic_beast relic_orc relic_dragon relic_demon relic_nameless");
        for (String set : "star mill dawn_oath tree mine deep_oath crypt moon meteor arena ember_oath forge marshal nameless".split(" "))
            for (String part : List.of("helmet", "chestplate", "leggings", "boots")) ITEMS.add("armor:" + set + "_" + part);
        add("accessory:", "straw_hat mill_weight slime_button bandit_purse mist_veil ring_of_rings two_faced_medal foreman_whistle bog_bottle tomb_rosary siege_pauldron mane_cloak scorch_ember crucible_tongs tax_receipt colonel_epaulette usher_gloves gate_key "
                + "hollow_helmet rotheart_seed thirteenth_toll kings_confession champion_belt gold_tear truce_ribbon broken_crown lamp_oil golden_plume thirteen_pages moon_tear star_core roadside_charm");
    }
    private static void area(String id, String monsters) { MONSTERS.put(id, List.of(monsters.split(" "))); }
    private static void add(String kind, String ids) { for (String id : ids.split(" ")) ITEMS.add(kind + id); }
    private static void essence(String line, int from, int to) { for (int tier = from; tier <= to; tier++) ITEMS.add("material:" + line + "_essence_t" + tier); }
    public static Set<String> monsters() {
        return Stream.of(MONSTERS.values().stream().flatMap(List::stream), BOSSES.stream(), EVENTS.stream()).flatMap(ids -> ids).collect(Collectors.toCollection(TreeSet::new));
    }
}
