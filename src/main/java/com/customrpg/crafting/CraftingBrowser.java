package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.crafting.CraftingCatalog.*;
import com.customrpg.items.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** The book of the workshop: what there is, what is missing, and one click to make it. */
public final class CraftingBrowser extends Menu {
    enum Tab {
        SUIT("首領套裝", Material.NETHERITE_HELMET, "核心、綁材、那個地方的怪物素材"), POTION("藥水和飲料", Material.POTION, "大部分在拾星村就做得出來"),
        BINDING("綁材", Material.STRING, "三份搓成高一階，或把核心拆開"), MATERIAL("素材", Material.ECHO_SHARD, "從哪裡來、能做什麼"), UPGRADE("升階", Material.SMITHING_TABLE, "做好的東西帶到下一階，強化保留一半");
        final String title, hint; final Material look;
        Tab(String title, Material look, String hint) { this.title = title; this.look = look; this.hint = hint; }
    }
    private static final int FIRST = 18, MAKE = 33, RESULT = 24, BACK = 45, SHEET = 27, MANY = 8;
    private static final Map<String, Material> BANNERS = Map.of("dawn", Material.YELLOW_BANNER, "deep", Material.PURPLE_BANNER, "ember", Material.RED_BANNER, "nameless", Material.LIGHT_GRAY_BANNER);
    private final CraftingModule module;
    private final Workshop workshop;
    /** The line on show, or null when a tab is. */
    private String line;
    private int tier, page;
    private Tab tab;
    private Formula detail;
    private int piece = -1;

    CraftingBrowser(CustomRPG plugin, Player player, CraftingModule module) {
        super(plugin, player, 6, "工坊");
        this.module = module; workshop = module.workshop();
        int level = plugin.getPlayerStatsManager().getStats(player).getLevel();
        // The book opens where the player is in the story.
        Craft now = module.catalog().crafts().values().stream().filter(craft -> craft.tier().level() <= level).max(Comparator.comparingInt(craft -> craft.tier().id())).orElse(null);
        if (now == null) tab = Tab.POTION; else { line = now.line().id(); tier = now.tier().id(); }
    }
    CraftingBrowser on(Tab tab) { show(tab); return this; }
    private void show(Tab tab) { this.tab = tab; line = null; page = 0; detail = null; piece = -1; }
    private void show(String line, int tier) { this.line = line; this.tier = tier; tab = null; detail = null; piece = -1; }

    @Override protected void draw() {
        if (detail != null) { detail(); return; }
        if (piece >= 0) { raise(); return; }
        tabs();
        if (line != null) craft();
        else switch (tab) {
            case SUIT -> list(module.formulas().making("armor"));
            case POTION -> list(module.formulas().making("potion"));
            case BINDING -> list(module.formulas().making("material"));
            case MATERIAL -> sheet(module.catalog().materials().keySet().stream().map(id -> module.items().material(id, 1)).toList());
            case UPGRADE -> pieces();
        }
    }
    private void tabs() {
        int slot = 0;
        for (Line each : module.catalog().lines().values()) {
            if (slot > 3) break;
            List<Integer> own = tiers(each.id());
            if (own.isEmpty()) continue;
            boolean here = each.id().equals(line);
            button(slot++, picture(BANNERS.getOrDefault(each.id(), Material.WHITE_BANNER), Component.text(each.name() + (here ? "　◀" : ""), net.kyori.adventure.text.format.TextColor.color(each.theme().color())),
                    List.of(Component.text(CraftingItems.numeral(own.getFirst()) + (own.size() > 1 ? "到" + CraftingItems.numeral(own.getLast()) : "") + "階", HINT), Component.text("武器都有「" + each.effect().kind().label + "」", HINT))),
                    shift -> show(each.id(), own.contains(tier) ? tier : own.getFirst()));
        }
        for (Tab each : Tab.values()) button(4 + each.ordinal(), picture(each.look, each.title + (each == tab ? "　◀" : ""), GOLD, each.hint), shift -> show(each));
    }
    private List<Integer> tiers(String line) { return module.catalog().crafts().values().stream().filter(craft -> craft.line().id().equals(line)).map(craft -> craft.tier().id()).sorted().toList(); }

    private void craft() {
        List<Integer> own = tiers(line);
        for (int i = 0; i < own.size(); i++) {
            int number = own.get(i);
            Craft craft = module.catalog().crafts().get(line + "_t" + number);
            button(9 + i, picture(number == tier ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, CraftingItems.numeral(number) + "階　" + craft.people(), GOLD, craft.tier().level() + " 級可以用"), shift -> show(line, number));
        }
        Bag bag = Bag.of(player);
        for (Kind kind : Kind.values()) offer(kind.weapon() ? FIRST + kind.ordinal() : FIRST + 1 + kind.ordinal() + (kind.slot().isArmor() ? 0 : 1), module.formulas().get(line + "_t" + tier + "_" + kind.id()), bag);
        hint("綠色的現在就做得出來", "點一下看材料");
    }
    private void list(List<Formula> formulas) {
        List<Formula> known = formulas.stream().filter(formula -> plugin.getItemRefs().known(formula.result())).toList();
        Bag bag = Bag.of(player);
        pages(known.size());
        for (int i = page * SHEET; i < Math.min(known.size(), (page + 1) * SHEET); i++) offer(9 + i % SHEET, known.get(i), bag);
        if (known.isEmpty()) icon(22, picture(Material.COBWEB, "這一頁還是空的", HINT));
        hint("綠色的現在就做得出來", "點一下看材料");
    }
    private void sheet(List<ItemStack> items) {
        pages(items.size());
        for (int i = page * SHEET; i < Math.min(items.size(), (page + 1) * SHEET); i++) icon(9 + i % SHEET, items.get(i));
    }
    private void pages(int count) {
        page = Math.clamp(page, 0, Math.max(0, (count - 1) / SHEET));
        if (page > 0) button(45, picture(Material.ARROW, "上一頁", GOLD), shift -> page--);
        if ((page + 1) * SHEET < count) button(53, picture(Material.ARROW, "下一頁", GOLD), shift -> page++);
    }
    private void hint(String... lines) { icon(49, picture(Material.BOOK, "工坊", GOLD, lines)); }

    private void offer(int slot, Formula formula, Bag bag) {
        if (formula == null) return;
        ItemStack item = plugin.getItemRefs().create(formula.result(), formula.amount());
        if (item == null) return;
        boolean ready = workshop.affords(bag, formula.needs());
        button(slot, noted(item, List.of(ready ? Component.text("✔ 材料齊了", GOOD) : Component.text("還缺 " + missing(bag, formula.needs()), BAD))), shift -> detail = formula);
    }
    private String missing(Bag bag, List<Need> needs) {
        return String.join("、", needs.stream().filter(need -> workshop.has(bag, need) < need.amount()).map(need -> name(need) + " " + (need.amount() - workshop.has(bag, need))).toList());
    }
    private String name(Need need) { return String.join(" 或 ", need.refs().stream().map(module::name).toList()); }
    private List<Component> list(Bag bag, List<Need> needs) {
        List<Component> lines = new ArrayList<>();
        for (Need need : needs) {
            int own = workshop.has(bag, need);
            lines.add(Component.text((own >= need.amount() ? "✔ " : "✘ ") + name(need) + "　" + own + " / " + need.amount(), own >= need.amount() ? GOOD : BAD));
        }
        return lines;
    }
    private void back() { button(BACK, picture(Material.ARROW, "回去", GOLD), shift -> { detail = null; piece = -1; }); }

    private void detail() {
        Formula formula = detail;
        List<Need> grid = formula.grid();
        for (int i = 0; i < 9; i++) if (grid.get(i) != null) icon(10 + i / 3 * 9 + i % 3, plugin.getItemRefs().create(grid.get(i).refs().getFirst(), 1));
        icon(RESULT, plugin.getItemRefs().create(formula.result(), formula.amount()));
        Bag bag = Bag.of(player);
        boolean stack = !formula.result().startsWith("gear:") && !formula.result().startsWith("armor:");
        List<Component> lines = list(bag, formula.needs());
        lines.add(Component.empty());
        lines.add(Component.text(stack ? "點一下做一次，Shift 做 " + MANY + " 次" : "點一下就做", HINT));
        button(MAKE, picture(workshop.affords(bag, formula.needs()) ? Material.CRAFTING_TABLE : Material.BARRIER, Component.text("動手", GOLD), lines), shift -> make(formula, shift && stack ? MANY : 1));
        icon(49, picture(Material.CRAFTING_TABLE, "也可以去工作台做", GOLD, formula.shape().isEmpty() ? "左邊這些東西放進去，怎麼排都行" : "照左邊的樣子排"));
        back();
    }
    private void make(Formula formula, int times) {
        int made = 0;
        Workshop.Answer answer = Workshop.Answer.DONE;
        while (made < times && (answer = workshop.make(player, formula)) == Workshop.Answer.DONE) made++;
        if (made == 0) { refuse(why(answer)); return; }
        sound("block.smithing_table.use", 1.1f);
        say("做好了：" + module.name(formula.result()) + (made * formula.amount() > 1 ? " ×" + made * formula.amount() : ""), GOOD);
    }
    private static String why(Workshop.Answer answer) {
        return switch (answer) { case MISSING -> "材料不夠。差的那幾樣寫在按鈕上。"; case FULL -> "背包滿了。先清出位置，材料還在你身上。"; default -> "東西不在原來的地方了。再看一次。"; };
    }

    private void pieces() {
        var pieces = workshop.pieces(player);
        if (pieces.isEmpty()) icon(22, picture(Material.COBWEB, "背包裡沒有能升階的東西", HINT, "只認工坊做的裝備。穿在身上的先脫下來。", "無名那一階已經到頂了。"));
        int slot = 9;
        Bag bag = Bag.of(player);
        for (var entry : pieces.entrySet()) {
            if (slot > 44) break;
            Gear next = workshop.next(entry.getValue());
            boolean ready = workshop.affords(bag, workshop.price(next));
            button(slot++, noted(bag.at(entry.getKey()), List.of(Component.text("→ " + next.name() + "（" + next.tier().level() + " 級）", GOLD),
                    ready ? Component.text("✔ 材料齊了", GOOD) : Component.text("還缺 " + missing(bag, workshop.price(next)), BAD))), shift -> piece = entry.getKey());
        }
        hint("材料只要重做的一半，也不用核心", "強化等級和附魔跟著走，強化留一半");
    }
    private void raise() {
        Bag bag = Bag.of(player);
        String id = module.items().productId(bag.at(piece));
        Gear next = id == null ? null : workshop.next(module.catalog().gear().get(id));
        if (next == null) { piece = -1; show(Tab.UPGRADE); draw(); return; }
        int slot = piece;
        icon(20, bag.at(slot));
        icon(22, picture(Material.ARROW, "變成", GOLD));
        icon(RESULT, workshop.raised(bag.at(slot), next));
        List<Component> lines = list(bag, workshop.price(next));
        lines.add(Component.empty());
        int enhanced = CraftingItems.enhanced(bag.at(slot));
        if (enhanced > 0) lines.add(Component.text("強化 +" + enhanced + " 會變成 +" + workshop.kept(enhanced), NamedTextColor.YELLOW));
        int level = plugin.getPlayerStatsManager().getStats(player).getLevel();
        if (level < next.tier().level()) lines.add(Component.text("你現在 " + level + " 級，升完要 " + next.tier().level() + " 級才能用", BAD));
        lines.add(Component.text("點一下就升，舊的不會還你", HINT));
        button(MAKE, picture(Material.SMITHING_TABLE, Component.text("升階", GOLD), lines), shift -> {
            var answer = workshop.upgrade(player, slot, id);
            piece = -1;
            if (answer != Workshop.Answer.DONE) { refuse(why(answer)); return; }
            sound("block.anvil.use", 1.2f);
            say("它換了一個名字：" + next.name(), GOOD);
        });
        back();
    }
}
