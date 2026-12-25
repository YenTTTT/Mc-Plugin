package com.customrpg.crown.road;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.quest.LogPage;
import com.customrpg.crown.quest.LogWriter;
import com.customrpg.crown.quest.Narrator;
import com.customrpg.rewards.Reward;
import com.customrpg.vfx.VisualStage;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * Thirteen pages that nobody signed, scattered over the map (crown/lore.yml). Everybody finds them for themselves: a page
 * lies there only for those who have not read it. Who has all of them may leave them at the thirteenth pedestal.
 */
public final class LorePages implements Listener {
    record Page(int number, String title, String hint, Location at, List<String> lines) {}
    private static final String FOUND = "lore.", ALL = "lore.all", CARVED = "lore.carved";
    private static final double WAKES = 40, SHOWS = 28;
    private static final TextColor PALE = TextColor.color(0xB8BCC6), SOUL = TextColor.color(0x5FD3D3);

    private final CustomRPG plugin;
    private final CrownModule crown;
    private final UUID stage = UUID.randomUUID();
    private final Map<Integer, Page> pages = new TreeMap<>();
    private final Map<String, String> texts = new HashMap<>();
    /** Sheet and box of every page somebody is near to. */
    private final Map<Integer, List<Entity>> lying = new HashMap<>();
    /** The stone is being carved for them. */
    private final Set<UUID> carving = new HashSet<>();

    LorePages(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    void start() {
        read();
        crown.quests().journal().add("pages", 30, new Collection());
        crown.travel().monuments().onThirteenth(this::carve);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    void shutdown() {
        HandlerList.unregisterAll(this);
        crown.travel().monuments().onThirteenth(player -> false);
        tidy();
    }
    void reload() { tidy(); read(); }
    private void tidy() {
        List.copyOf(lying.keySet()).forEach(this::pickUp);
        pages.clear();
        if (plugin.getVfxService() != null) plugin.getVfxService().cancel(stage);
    }
    private void read() {
        var yaml = crown.world().read("crown/lore.yml");
        texts.clear();
        var words = yaml.getConfigurationSection("texts");
        if (words != null) for (String key : words.getKeys(false)) texts.put(key, words.getString(key));
        int number = 0;
        for (Map<?, ?> row : yaml.getMapList("pages")) {
            number++;
            if (row.get("at") instanceof List<?> at && at.size() == 3 && row.get("lines") instanceof List<?> lines && row.get("title") instanceof String title)
                pages.put(number, new Page(number, title, String.valueOf(row.get("hint")), new Location(crown.world().world(), whole(at.get(0)) + .5, whole(at.get(1)), whole(at.get(2)) + .5), lines.stream().map(String::valueOf).toList()));
            else plugin.getLogger().warning("[Crown] lore.yml：殘頁 " + number + " 要有 title、at: [x, y, z] 和 lines");
        }
    }
    private static int whole(Object value) { return ((Number) value).intValue(); }
    private String text(String key) { return texts.getOrDefault(key, "……"); }

    java.util.Collection<Page> pages() { return Collections.unmodifiableCollection(pages.values()); }
    boolean has(Player player, int page) { return crown.progress().of(player).has(FOUND + page); }
    int count(Player player) { return (int) pages.keySet().stream().filter(page -> has(player, page)).count(); }

    // ---- sheets on the ground
    void second(List<Player> players) {
        for (Page page : pages.values()) {
            var near = players.stream().filter(player -> !has(player, page.number) && player.getLocation().distance(page.at) <= WAKES).toList();
            var things = lying.get(page.number);
            if (things != null && (near.isEmpty() || things.stream().anyMatch(thing -> !thing.isValid()))) { pickUp(page.number); things = null; }
            if (near.isEmpty() || !page.at.getWorld().isPositionLoaded(page.at)) continue;
            if (things == null) lying.put(page.number, things = lay(page));
            for (Player player : near) if (player.getLocation().distance(page.at) <= SHOWS) for (Entity thing : things) player.showEntity(plugin, thing);
        }
    }
    private void pickUp(int page) {
        var things = lying.remove(page);
        if (things != null) things.forEach(Entity::remove);
    }
    private List<Entity> lay(Page page) {
        Location at = page.at.clone();
        at.setYaw(page.number * 47 % 360);
        ItemDisplay sheet = at.getWorld().spawn(at, ItemDisplay.class, made -> {
            own(made);
            made.setItemStack(plugin.getItemRefs().create("vanilla:paper", 1));
            made.setBrightness(new Display.Brightness(11, 11));
            // Lying flat, one corner a little up, as if somebody had just put it down.
            made.setTransformation(new Transformation(new Vector3f(0, .05f, 0), new Quaternionf().rotateX((float) Math.toRadians(-84)).rotateY(.06f), new Vector3f(.62f), new Quaternionf()));
        });
        Interaction box = at.getWorld().spawn(at, Interaction.class, made -> {
            own(made);
            made.setInteractionWidth(.9f);
            made.setInteractionHeight(.5f);
            made.setResponsive(true);
        });
        return List.of(sheet, box);
    }
    private static void own(Entity entity) {
        entity.setPersistent(false);
        CrownTags.own(entity, "lore");
        entity.setVisibleByDefault(false);
    }
    private boolean touched(Player player, Entity entity) {
        for (var entry : lying.entrySet()) if (entry.getValue().stream().anyMatch(thing -> thing.getUniqueId().equals(entity.getUniqueId()))) { find(player, pages.get(entry.getKey())); return true; }
        return false;
    }
    void find(Player player, Page page) {
        if (!crown.progress().of(player).mark(FOUND + page.number)) return;
        lying.getOrDefault(page.number, List.of()).forEach(thing -> player.hideEntity(plugin, thing));
        if (plugin.getVfxService() != null) plugin.getVfxService().show(stage, "lore_found", page.at, player.getLocation().toVector().subtract(page.at.toVector()).setY(0).add(new Vector(0, 0, .001)).normalize(), LoreVfx.found(), 0, VisualStage.STATUS);
        player.playSound(page.at, "item.book.page_turn", 1, .7f);
        int have = count(player);
        player.sendMessage(Component.text("　" + text("found") + "　", NamedTextColor.GRAY, TextDecoration.ITALIC).append(Component.text(have + "／" + pages.size(), PALE)));
        crown.quests().narrator().later(player, 24, () -> show(player, page));
        bind(player);
    }
    /** For all the pages. Whoever leaves before it is handed over gets it when they come back. */
    private void bind(Player player) {
        if (pages.isEmpty() || count(player) < pages.size() || crown.progress().of(player).has(ALL)) return;
        crown.quests().narrator().later(player, 100, () -> {
            if (!crown.progress().of(player).mark(ALL)) return;
            player.sendMessage(Component.text("　" + text("all"), SOUL, TextDecoration.ITALIC));
            new Reward(0, 0, List.of(Reward.Entry.parse("accessory:thirteen_pages"))).grant(plugin, player);
            crown.progress().settle(player);
        });
    }
    private static void show(Player player, Page page) {
        Component content = Component.text(page.title, NamedTextColor.DARK_GRAY, TextDecoration.ITALIC).append(Component.newline());
        for (String line : page.lines) content = content.append(Component.newline()).append(Component.text(line, NamedTextColor.BLACK).decoration(TextDecoration.ITALIC, false));
        player.openBook(Book.book(Component.text(page.title), Component.empty(), List.of(content)));
    }
    void forget(Player player) { lying.values().forEach(things -> things.forEach(thing -> player.hideEntity(plugin, thing))); }

    // ---- the end of it
    /** A touch on the thirteenth pedestal. True when the pages had something to say to it. */
    private boolean carve(Player player) {
        var log = crown.progress().of(player);
        if (!log.has(ALL) || log.has(CARVED)) return false;
        if (!crown.quests().finished(player)) { player.sendMessage(Component.text("　" + text("early"), NamedTextColor.GRAY, TextDecoration.ITALIC)); return true; }
        if (!carving.add(player.getUniqueId())) return true;
        Location foot = crown.travel().monuments().thirteenth();
        String name = crown.travel().monuments().lostName();
        if (plugin.getVfxService() != null) plugin.getVfxService().show(stage, "lore_carved", foot, crown.travel().monuments().middle(true).toVector().subtract(foot.toVector()).setY(0).normalize(), LoreVfx.carved(name), 0, VisualStage.SKILL);
        var narrator = crown.quests().narrator();
        int delay = 20;
        for (String key : List.of("carve1", "carve2", "carve3")) { narrator.later(player, delay, () -> player.sendMessage(Component.text("　" + text(key), NamedTextColor.GRAY, TextDecoration.ITALIC))); delay += 44; }
        narrator.later(player, delay, () -> {
            if (!carving.remove(player.getUniqueId()) || !log.mark(CARVED)) return;
            Narrator.title(player, Component.text(name, SOUL), Component.text(text("carved"), NamedTextColor.WHITE), 70);
            new Reward(0, 0, List.of(Reward.Entry.parse("weapon:relic_nameless"))).grant(plugin, player);
            crown.progress().settle(player);
        });
        return true;
    }

    /** {@code /quest pages} */
    private final class Collection implements LogPage {
        @Override public String title(Player player) { return count(player) == 0 ? null : text("title") + "　" + count(player) + "／" + pages.size(); }
        @Override public void write(Player player, LogWriter out) {
            out.heading(text("title")).quiet(text("about"));
            for (Page page : pages.values()) if (!has(player, page.number)) out.quiet("・" + page.hint);
            for (Page page : pages.values()) if (has(player, page.number)) {
                out.page().heading(page.title).space();
                page.lines.forEach(out::text);
            }
        }
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { bind(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { carving.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void onTouch(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && touched(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) { if (touched(event.getPlayer(), event.getAttacked())) event.setCancelled(true); }
}
