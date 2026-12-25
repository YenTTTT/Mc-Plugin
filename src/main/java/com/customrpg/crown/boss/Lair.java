package com.customrpg.crown.boss;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.gui.ActionBar;
import com.customrpg.mobs.combat.Act;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;
import java.util.function.Function;

/** The home of one boss: who wakes it, who takes part, and when a fight is over. Everybody's rules are here, the boss's own are in its {@link Fight}. */
final class Lair {
    static final int WON = 120 * 20, LOST = 20 * 20, AWAY = 8, EMPTY = 10;
    private static final int HINT = 60 * 20;
    private static final double LEVEL = 5;
    private final CustomRPG plugin;
    private final Progress progress;
    private final CrownData.Boss boss;
    private final BossPlan plan;
    private final BossArena arena;
    private final Function<Fight.Setting, Fight> maker;
    private final Cast cast;
    private final Spoils spoils;
    private final int step;
    private final Map<UUID, Long> hinted = new HashMap<>();
    /** Seconds outside, for everybody who takes part. */
    private final Map<UUID, Integer> away = new HashMap<>();
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    private Fight fight;
    private Act clock;
    private List<Player> winners;
    private long ready = 0;
    private int empty;
    private boolean stuck;

    /** @param step the main quest step that asks for this boss */
    Lair(CustomRPG plugin, Progress progress, CrownData.Boss boss, BossPlan plan, BossArena arena, int step, Function<Fight.Setting, Fight> maker, Cast cast, Spoils spoils) {
        this.plugin = plugin;
        this.progress = progress;
        this.boss = boss;
        this.plan = plan;
        this.arena = arena;
        this.step = step;
        this.maker = maker;
        this.cast = cast;
        this.spoils = spoils;
    }
    CrownData.Boss boss() { return boss; }
    Fight fight() { return fight; }
    boolean busy() { return fight != null; }
    private long now() { return plugin.getMonsterCombat().now(); }
    /** Seconds until it can be woken again. */
    int rest() { return (int) Math.max(0, Math.ceilDiv(ready - now(), 20)); }

    // ---- asleep

    void second() {
        if (fight != null) { watch(); return; }
        Player waker = null;
        for (Player player : plugin.getMonsterCombat().players(arena.center(), plan.wake())) {
            if (Math.abs(player.getLocation().getY() - arena.floor()) > LEVEL) continue;
            if (progress.of(player).step() < step) hint(player, plan.line("hint", Set.of(), new Random()));
            else if (waker == null) waker = player;
        }
        if (waker == null) return;
        if (now() >= ready) wake();
        else hint(waker, "地上還是熱的。大概再 " + rest() + " 秒，牠會再站起來。");
    }
    private void hint(Player player, String line) {
        Long last = hinted.get(player.getUniqueId());
        if (line == null || last != null && now() - last < HINT) return;
        hinted.put(player.getUniqueId(), now());
        player.sendMessage(Component.text(line, NamedTextColor.GRAY, TextDecoration.ITALIC));
    }
    /** @return false when a fight is running already or there is no room for the boss */
    boolean wake() {
        if (fight != null) return false;
        Fight next = maker.apply(new Fight.Setting(plugin, boss, plan, arena, cast, new Random()));
        clearOut();
        if (!next.begin()) {
            // Tried again every second for as long as somebody waits. Said once.
            if (!stuck) plugin.getLogger().warning("[Crown] 叫不醒 " + boss.name() + "，那裡放不下，或是還沒載入：" + boss.at());
            stuck = true;
            return false;
        }
        stuck = false;
        fight = next;
        winners = null;
        away.clear();
        empty = 0;
        clock = plugin.getMonsterCombat().scene(() -> fight == next && next.state() != Fight.State.OVER).every(1, 1, Integer.MAX_VALUE, i -> { next.advance(); if (i % 5 == 0) show(); })
                .onEnd(done -> { if (fight == next) finish(); });
        announce();
        show();
        return true;
    }
    /** Ordinary monsters do not stand in the way. */
    private void clearOut() {
        for (Entity entity : arena.world().getNearbyEntities(arena.center(), arena.radius(), 8, arena.radius()))
            if (!(entity instanceof Player) && !CrownTags.area(entity).isEmpty() && arena.contains(entity.getLocation())) entity.remove();
    }
    private void announce() {
        var title = Title.title(Component.text(boss.name(), TextColor.color(plan.theme().accent()), TextDecoration.BOLD), Component.text(boss.intro(), NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(2600), Duration.ofMillis(700)));
        for (Player player : fight.audience()) { player.showTitle(title); player.sendMessage(Component.text(boss.intro(), NamedTextColor.GRAY, TextDecoration.ITALIC)); }
    }

    // ---- awake

    private void watch() {
        if (fight.state() == Fight.State.FALL) return;
        if (!fight.body().isValid()) { reset(); return; }
        Set<UUID> here = new HashSet<>();
        for (Player player : fight.fighters()) { here.add(player.getUniqueId()); if (away.put(player.getUniqueId(), 0) == null) player.showBossBar(bar); }
        for (UUID id : List.copyOf(away.keySet())) if (!here.contains(id)) leave(id);
        empty = here.isEmpty() ? empty + 1 : 0;
        if (empty >= EMPTY) reset();
    }
    /** Outside, dead or gone. Whoever comes back in time never left; whoever comes back later joins again. */
    private void leave(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        if (player == null) { away.remove(id); return; }
        int seconds = away.merge(id, 1, Integer::sum);
        if (seconds < AWAY && !player.isDead()) {
            ActionBar.say(player, Component.text("你離開了牠的地盤。" + (AWAY - seconds) + " 秒內回來，還算數。", NamedTextColor.RED));
            return;
        }
        away.remove(id);
        player.hideBossBar(bar);
    }
    boolean takesPart(Player player) { return away.containsKey(player.getUniqueId()); }
    /** Null as well for those who are outside at the moment, or have just woken up at home. */
    BossService.Bout bout(Player player) {
        if (fight == null || away.getOrDefault(player.getUniqueId(), 1) > 0 || fight.state() != Fight.State.ENTRANCE && fight.state() != Fight.State.FIGHT) return null;
        return new BossService.Bout(boss.id(), fight.phases() > 1 && fight.phase() >= fight.phases());
    }

    private void show() {
        if (fight == null) return;
        String marks = "◆".repeat(Math.max(0, fight.phases() - fight.phase() + 1)) + "◇".repeat(Math.max(0, fight.phase() - 1));
        Component name = Component.text(boss.name(), TextColor.color(plan.theme().accent()));
        if (fight.phases() > 1) name = name.append(Component.text("  " + marks, NamedTextColor.GRAY));
        if (fight.isOpen()) name = name.append(Component.text("  破綻", NamedTextColor.GOLD, TextDecoration.BOLD));
        else if (fight.enraged()) name = name.append(Component.text("  失去耐心", NamedTextColor.RED));
        bar.name(name);
        bar.progress((float) (fight.state() == Fight.State.FALL ? 0 : fight.health()));
        bar.color(fight.isOpen() ? BossBar.Color.YELLOW : fight.enraged() ? BossBar.Color.RED : BossBar.Color.WHITE);
    }

    // ---- the end

    /** The players lost, left, or an admin stopped it. */
    void reset() {
        if (fight == null) return;
        Fight lost = fight;
        if (lost.state() != Fight.State.FALL) {
            lost.speak("reset");
            if (lost.body().isValid()) plugin.getMonsterCombat().stage().show(UUID.randomUUID(), "vanish", lost.body().getLocation(), new Vector(0, 0, 1),
                    new BossVfx.Vanish(plan.theme().block()), 0, com.customrpg.vfx.VisualStage.SKILL);
        }
        finish();
    }
    void slain(MobSlainEvent event) { winners = event.credited(); }
    /** The last blow landed. When nobody has said yet who earned it, it is settled now; the rest is a scene of some seconds. */
    void died() {
        if (winners == null) {
            var fighters = plugin.getKillCredit().fighters(fight.body(), null, "BOSS");
            if (!fighters.isEmpty()) plugin.getKillCredit().slain(fight.body(), "boss_" + boss.id(), "BOSS", boss.level(), fighters.getFirst());
        }
        if (winners != null) spoils.owe(winners, boss, plan.loot());
        fight.fallen();
        show();
    }
    private void finish() {
        Fight over = fight;
        fight = null;
        boolean won = winners != null;
        ready = now() + (won ? WON : LOST);
        clock.stop();
        over.end();
        for (UUID id : away.keySet()) { Player player = plugin.getServer().getPlayer(id); if (player != null) player.hideBossBar(bar); }
        away.clear();
        if (won) spoils.due(boss);
        winners = null;
    }
    /** Who quits takes the bar along, or the bar would hold on to a player who no longer exists. */
    void forget(Player player) {
        hinted.remove(player.getUniqueId());
        if (away.remove(player.getUniqueId()) != null) player.hideBossBar(bar);
    }
    /** For admins: the next one may come at once. */
    void rested() { ready = 0; }
}
