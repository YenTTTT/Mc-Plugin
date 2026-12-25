package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.quest.Narrator;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;

/** How the story begins at the star spring, and how it ends in the hall of fate. Each is played once for every player. */
final class Scenes implements Listener {
    private static final String WOKEN = "scene.woken", ENDED = "scene.ended";
    private static final TextColor GOLD = TextColor.color(0xE8B84B);
    private static final int CARVING = 175, CARD = 64;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Monuments monuments;
    /** Players in the middle of the ending. */
    private final Set<UUID> watching = new HashSet<>();
    private final Set<BukkitTask> pending = new HashSet<>();
    private YamlConfiguration story = new YamlConfiguration();
    Scenes(CustomRPG plugin, CrownModule crown, Monuments monuments) { this.plugin = plugin; this.crown = crown; this.monuments = monuments; }
    void read(YamlConfiguration story) { this.story = story; }
    void clear() { pending.forEach(BukkitTask::cancel); pending.clear(); watching.clear(); }

    @EventHandler(priority = EventPriority.MONITOR) public void onJoin(PlayerJoinEvent event) { greet(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void onWorld(PlayerChangedWorldEvent event) { greet(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { watching.remove(event.getPlayer().getUniqueId()); }

    void second(Player player) {
        greet(player);
        // Whoever was torn away in the middle of the credits sees them the next time they come home.
        if (crown.quests().finished(player) && !crown.progress().of(player).has(ENDED) && plays(player) && home(player)
                && !plugin.getCombatBalance().inCombat(player) && !crown.npcs().talking(player)) end(player);
    }
    private static boolean plays(Player player) { return !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE); }
    private boolean home(Player player) {
        var village = crown.data().nearestPlace(crown.data().spawn().x(), crown.data().spawn().z()).area();
        Location at = player.getLocation();
        return village.contains(at.getX(), at.getY(), at.getZ());
    }
    private void later(Player player, int ticks, Runnable action) { later(player, ticks, action, () -> {}); }
    /** @param otherwise when the player is no longer in this world by then */
    private void later(Player player, int ticks, Runnable action, Runnable otherwise) {
        BukkitTask[] task = {null};
        task[0] = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pending.remove(task[0]);
            if (player.isOnline() && crown.world().is(player.getWorld())) action.run(); else otherwise.run();
        }, ticks);
        pending.add(task[0]);
    }

    // ---- waking up

    private void greet(Player player) {
        if (!crown.world().is(player.getWorld()) || !plays(player)) return;
        var log = crown.progress().of(player);
        // Who is further on, or came before this was written, has been awake for a while.
        if (log.mark(WOKEN) && log.step() == 1) wake(player);
    }
    /** The eyes stay dark for three seconds; hands and feet are free all the time. */
    void wake(Player player) {
        player.teleport(crown.data().spawn().in(crown.world().world()));
        player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 70, 0, false, false, false));
        Narrator.title(player, Component.empty(), Component.text(story.getString("beginning.dark", ""), NamedTextColor.GRAY), 40);
        player.playSound(player.getLocation(), "ambient.underwater.loop.additions", .6f, .7f);
        later(player, 50, () -> show(player, "scene_awakening", spring(), new Vector(0, 0, 1), SceneVfx.awakening()));
        later(player, 95, () -> {
            Narrator.title(player, Component.text("碎冠紀元", GOLD, TextDecoration.BOLD), Component.text(story.getString("beginning.title", ""), NamedTextColor.WHITE), 60);
            player.playSound(player.getLocation(), "ui.toast.challenge_complete", .6f, .8f);
        });
        int at = 190;
        for (String line : story.getStringList("beginning.lines")) { later(player, at, () -> { if (waiting(player)) tell(player, line); }); at += 45; }
        later(player, at, () -> {
            if (!waiting(player)) return;
            crown.quests().announce(player);
            player.sendMessage(Component.text("　" + story.getString("beginning.hint", ""), NamedTextColor.AQUA));
        });
    }
    /** Nobody is talked over: who has found 燈伯 by now knows what to do. */
    private boolean waiting(Player player) { return crown.progress().of(player).step() == 1 && !crown.npcs().talking(player); }
    /** The water of the star spring: the middle of the village, at the height of its ground. */
    private Location spring() {
        var village = crown.data().nearestPlace(crown.data().spawn().x(), crown.data().spawn().z()).area();
        return new Location(crown.world().world(), village.x() + .5, crown.data().spawn().y(), village.z() + .5);
    }

    // ---- coming home

    /** The name is carved, the crown becomes whole and lets go, and the credits run over it. */
    void end(Player player) {
        Location stone = monuments.thirteenth();
        if (stone == null || !watching.add(player.getUniqueId())) return;
        tell(player, story.getString("ending.walk", ""));
        Narrator.title(player, Component.empty(), Component.text("……", NamedTextColor.GRAY), 30);
        later(player, 40, () -> {
            // Seven steps in front of the stone, where the crown above it can be seen as well.
            Location middle = monuments.middle(true);
            Vector out = middle.toVector().subtract(stone.toVector()).setY(0).normalize();
            Location seat = stone.clone().add(out.clone().multiply(7));
            seat.setX(seat.getBlockX() + .5); seat.setZ(seat.getBlockZ() + .5);
            player.teleport(seat.setDirection(out.multiply(-1).setY(.12)));
        });
        later(player, 60, monuments::carve);
        int at = 60 + CARVING;
        later(player, at, () -> {
            tell(player, story.getString("ending.name", "").replace("{name}", monuments.lostName()));
            monuments.crown();
        });
        at += 130;
        for (String card : story.getStringList("ending.credits")) {
            String[] parts = card.replace("{player}", player.getName()).split("\\|", 2);
            later(player, at, () -> Narrator.title(player, Component.text(parts[0], GOLD), Component.text(parts.length > 1 ? parts[1] : "", NamedTextColor.WHITE), CARD - 30));
            at += CARD;
        }
        for (String line : story.getStringList("ending.thanks")) { later(player, at, () -> tell(player, line.replace("{player}", player.getName()))); at += 40; }
        later(player, at, () -> {
            watching.remove(player.getUniqueId());
            boolean first = crown.progress().of(player).mark(ENDED);
            crown.progress().save(player.getUniqueId());
            player.playSound(player.getLocation(), "ui.toast.challenge_complete", .8f, 1);
            player.sendMessage(Component.text(story.getString("ending.after", ""), NamedTextColor.GREEN));
            if (first) for (Player other : plugin.getServer().getOnlinePlayers()) if (!other.equals(player))
                other.sendMessage(Component.text(player.getName() + " 走完了《碎冠紀元》。第十三席有人坐了。", GOLD));
        }, () -> watching.remove(player.getUniqueId()));
    }
    boolean ending(Player player) { return watching.contains(player.getUniqueId()); }
    private static void tell(Player player, String line) { if (!line.isEmpty()) player.sendMessage(Component.text("　" + line, NamedTextColor.GRAY, TextDecoration.ITALIC)); }
    private void show(Player player, String id, Location at, Vector ahead, Effect effect) {
        if (plugin.getVfxService() != null) plugin.getVfxService().show(player.getUniqueId(), id, at, ahead, effect, 0, VisualStage.SKILL);
    }
}
