package com.customrpg.crown.quest.play;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.Step;
import com.customrpg.crown.npc.Conversation;
import com.customrpg.races.people.RaceRuntime;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.utils.Faults;
import com.customrpg.utils.SkillDamageGuard;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * The scenes of the main quest: who has one before them, which are running, and how far everybody has come. Without an entry
 * in crown/plays.yml a step is done the plain way.
 */
public final class Plays implements CrownPart, Conversation, Listener {
    private static final String FILE = "crown/plays.yml", REACHED = "play.";
    /** Seconds a scene stays closed after it broke. */
    private static final int REPAIR = 30;
    /** So many falls make a scene easier. */
    private static final int FALLS = 3;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final RandomGenerator dice;
    private final Map<Integer, Play> running = new LinkedHashMap<>();
    private final Map<Integer, Integer> resting = new HashMap<>();
    /** A click may arrive as two events; a scene hears one per tick. */
    private final Map<UUID, Integer> touched = new HashMap<>();
    /** How often somebody has fallen in the scene that is due for them. */
    private final Map<UUID, Integer> falls = new HashMap<>();
    private final Set<String> complaints = new HashSet<>();
    private final Faults faults = new Faults();
    private PlayBook book;
    private BukkitTask clock;
    private int ticks;

    public Plays(CustomRPG plugin, CrownModule crown) { this(plugin, crown, new Random()); }
    public Plays(CustomRPG plugin, CrownModule crown, RandomGenerator dice) { this.plugin = plugin; this.crown = crown; this.dice = dice; }

    // ---- life

    @Override public void start() {
        read();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
        crown.music().source(30, this::cue);
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().skills(this::used);
        // Before the main quest itself, whose characters may have a part to play.
        crown.npcs().offer(-5, this);
        crown.command().add("play", "play <玩家> [next|done|again]　主線的玩法", this::command,
                words -> words.size() < 2 ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList() : words.size() == 2 ? List.of("next", "done", "again") : List.of());
    }
    @Override public void shutdown() {
        if (clock != null) { clock.cancel(); clock = null; }
        HandlerList.unregisterAll(this);
        List.copyOf(running.values()).forEach(this::close);
        resting.clear(); touched.clear();
    }
    /** Scenes that are running go on with the old texts. */
    @Override public void reload() { read(); }
    private void read() {
        complaints.clear();
        book = new PlayBook(crown.world().read(FILE), crown.data(), id -> plugin.getMobManager().getMobData(id) != null);
        book.problems().forEach(this::complain);
    }
    void complain(String problem) { if (complaints.add(problem)) plugin.getLogger().warning("[Crown] " + problem); }

    // ---- for the main quest

    public PlayBook book() { return book; }
    /** Whether this step is played instead of counted or merely told. */
    public boolean covers(Step step) { return step != null && book.of(step.number()) != null; }
    /** The scene this player has before them right now, or null. */
    public PlayPlan due(Player player) {
        Step step = crown.quests().step(player);
        PlayPlan plan = step == null ? null : book.of(step.number());
        return plan != null && crown.quests().called(player) ? plan : null;
    }
    private int stage(Player player, PlayPlan plan) { return Math.clamp(crown.progress().of(player).number(REACHED + plan.step()), 0, plan.stages().size() - 1); }
    /** The scene of this step if it is being played right now, or null. */
    Play running(int step) { return running.get(step); }
    /** The scene this player takes part in, or null while they are on their way or nothing is due. */
    private Play at(Player player) {
        PlayPlan plan = due(player);
        Play play = plan == null ? null : running.get(plan.step());
        return play != null && !play.over() && play.here(player) ? play : null;
    }
    /** What to do now, or an empty text when no scene is due. */
    public String goal(Player player) {
        PlayPlan plan = due(player);
        if (plan == null) return "";
        Play play = at(player);
        return plan.stages().get(play == null ? stage(player, plan) : play.number()).goal();
    }
    /** Null when there is nothing to count. */
    public Play.Tally tally(Player player) { Play play = at(player); return play == null ? null : play.tally(); }
    /** Where to go, or null when no scene is due. */
    public Location where(Player player) {
        PlayPlan plan = due(player);
        if (plan == null) return null;
        Play play = at(player);
        return play == null ? plan.stages().get(stage(player, plan)).start().in(crown.world().world()) : play.goal(player);
    }
    public boolean marked(Player player) { Play play = at(player); return play == null || play.marked(player); }
    /** The music of the scene somebody is in, or null. */
    private String cue(Player player) { Play play = at(player); return play == null || play.plan().cue().isEmpty() ? null : play.plan().cue(); }
    /** True inside a scene that is running. No ordinary monster has any business there. */
    public boolean occupied(Location at) { return running.values().stream().anyMatch(play -> !play.over() && play.plan().area().contains(at.getX(), at.getY(), at.getZ())); }
    /** Whether somebody is at the place of their scene: before it has begun, while it is played, or afterwards until they walk away. */
    public boolean claims(Player player) {
        Location at = player.getLocation();
        int step = crown.progress().of(player).step();
        for (int number = step - 1; number <= step; number++) {
            PlayPlan plan = book.of(number);
            if (plan != null && plan.area().contains(at.getX(), at.getY(), at.getZ())) return true;
        }
        return occupied(at);
    }
    /** Forgets how far somebody has come in this step. */
    public void forget(Player player, int step) {
        crown.progress().of(player).number(REACHED + step, 0);
        falls.remove(player.getUniqueId());
    }

    // ---- for the scenes

    /** Everybody there has at least come this far. */
    void reached(Play play, int stage) {
        for (Player player : play.heroes()) {
            var log = crown.progress().of(player);
            String key = REACHED + play.plan().step();
            if (log.number(key) >= stage) continue;
            log.number(key, stage);
            crown.progress().save(player.getUniqueId());
        }
    }
    void passed(Player player, PlayPlan plan) {
        if (due(player) != plan) return;
        falls.remove(player.getUniqueId());
        crown.quests().played(player, plan.step(), plan.end());
    }
    /** How often these people have fallen in their scene, on average, up to {@link #FALLS}. */
    int falls(Collection<Player> heroes) { return (int) Math.min(FALLS, heroes.stream().mapToInt(player -> falls.getOrDefault(player.getUniqueId(), 0)).average().orElse(0)); }

    // ---- the clock

    private void tick() {
        ticks += 2;
        for (Play play : List.copyOf(running.values())) guard(play, play::tick);
    }
    @Override public void second() {
        resting.replaceAll((step, left) -> left - 1);
        resting.values().removeIf(left -> left <= 0);
        for (Player player : crown.world().world().getPlayers()) {
            PlayPlan plan = due(player);
            if (plan == null || running.containsKey(plan.step()) || resting.containsKey(plan.step())) continue;
            Play play = PlayKinds.make(new Play.Setting(plugin, crown, plan, dice));
            if (!play.here(player)) continue;
            running.put(plan.step(), play);
            guard(play, () -> play.start(stage(player, plan)));
        }
        for (Play play : List.copyOf(running.values())) guard(play, () -> { if (!play.second()) close(play); });
    }
    private void close(Play play) { running.values().remove(play); play.close(); }
    /** A scene that breaks is cleared away and begins anew a little later. */
    private void guard(Play play, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) {
            faults.report(plugin.getLogger(), "[Crown] 主線第 " + play.plan().step() + " 步的玩法出錯，先收掉，等一下重來", error);
            resting.put(play.plan().step(), REPAIR);
            close(play);
        }
    }

    // ---- what people do

    @EventHandler public void onClick(PlayerInteractEntityEvent event) {
        for (Play play : List.copyOf(running.values())) if (play.owns(event.getRightClicked())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) touch(play, event.getPlayer(), event.getRightClicked());
            return;
        }
    }
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) {
        for (Play play : List.copyOf(running.values())) if (play.owns(event.getAttacked())) {
            event.setCancelled(true);
            touch(play, event.getPlayer(), event.getAttacked());
            return;
        }
    }
    private void touch(Play play, Player player, Entity box) {
        if (!Objects.equals(touched.put(player.getUniqueId(), ticks), ticks)) guard(play, () -> play.touched(player, box));
    }
    @EventHandler public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) for (Play play : List.copyOf(running.values())) guard(play, () -> play.bowed(event.getPlayer()));
    }
    private void used(Player player, TalentRuntime runtime) {
        if (running.isEmpty()) return;
        var use = runtime instanceof RaceRuntime ? Play.Use.RACE : Arrays.stream(TalentBranch.values()).anyMatch(branch -> plugin.getTalentRuntimes().of(branch) == runtime) ? Play.Use.TALENT : Play.Use.ART;
        for (Play play : List.copyOf(running.values())) guard(play, () -> play.used(player, use));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onStruck(EntityDamageEvent event) {
        if (running.isEmpty() || !CrownTags.owner(event.getEntity()).equals(Play.OWNER) || !(event.getEntity() instanceof LivingEntity body)) return;
        Player by = event instanceof EntityDamageByEntityEvent hit ? CombatBalance.playerSource(hit.getDamager()) : null;
        if (by == null && event.getDamageSource() != null) by = CombatBalance.playerSource(event.getDamageSource().getCausingEntity());
        if (by == null) return;
        Player player = by;
        boolean skill = SkillDamageGuard.unit(player) > 0;
        double damage = CombatBalance.rpgFinalDamage(event);
        for (Play play : List.copyOf(running.values())) guard(play, () -> play.struck(player, body, damage, skill));
    }
    @EventHandler public void onSlain(MobSlainEvent event) { for (Play play : List.copyOf(running.values())) guard(play, () -> play.slain(event)); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        Location at = player.getLocation();
        PlayPlan plan = due(player);
        if (plan != null && running.containsKey(plan.step()) && plan.area().contains(at.getX(), at.getY(), at.getZ())) falls.merge(player.getUniqueId(), 1, Integer::sum);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        touched.remove(event.getPlayer().getUniqueId());
        running.values().forEach(play -> play.forget(event.getPlayer()));
    }

    @Override public boolean talk(Player player, String npc) {
        for (Play play : List.copyOf(running.values())) {
            boolean[] answered = {false};
            guard(play, () -> answered[0] = play.spoken(player, npc));
            if (answered[0]) return true;
        }
        return false;
    }
    @Override public Sign sign(Player player, String npc) { return running.values().stream().anyMatch(play -> play.hosts(npc)) ? Sign.TALK : Sign.NONE; }
    @Override public boolean pressing(Player player, String npc) { return true; }

    // ---- admins

    private void command(CommandSender sender, List<String> words) {
        Player player = words.isEmpty() ? null : plugin.getServer().getPlayerExact(words.getFirst());
        if (player == null) { sender.sendMessage(Component.text("用法：/crown play <玩家> [next|done|again]", NamedTextColor.RED)); return; }
        PlayPlan plan = due(player);
        if (plan == null) { sender.sendMessage(Component.text(player.getName() + " 現在的步驟沒有玩法，或是還沒輪到。", NamedTextColor.RED)); return; }
        Play play = at(player);
        switch (words.size() < 2 ? "" : words.get(1)) {
            case "next" -> {
                if (play != null) guard(play, play::skip);
                else if (stage(player, plan) + 1 < plan.stages().size()) { crown.progress().of(player).number(REACHED + plan.step(), stage(player, plan) + 1); crown.quests().announce(player); }
                else passed(player, plan);
                sender.sendMessage(Component.text(player.getName() + " 往前一段。", NamedTextColor.GREEN));
            }
            case "done" -> { passed(player, plan); sender.sendMessage(Component.text(player.getName() + " 過了這一步的玩法。", NamedTextColor.GREEN)); }
            case "again" -> {
                if (play != null) close(play);
                forget(player, plan.step());
                crown.quests().announce(player);
                sender.sendMessage(Component.text(player.getName() + " 從頭開始這一步的玩法。", NamedTextColor.GREEN));
            }
            default -> {
                Location goal = where(player);
                sender.sendMessage(Component.text("第 " + plan.step() + " 步　" + plan.kind() + "　第 " + (stage(player, plan) + 1) + "／" + plan.stages().size() + " 段："
                        + (play == null ? "人還沒到" : "進行中，敵人 " + play.foes().size()) + "　目標 " + goal.getBlockX() + " " + goal.getBlockY() + " " + goal.getBlockZ(), NamedTextColor.GRAY));
            }
        }
    }
}
