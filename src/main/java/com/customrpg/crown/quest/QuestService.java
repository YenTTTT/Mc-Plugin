package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.*;
import com.customrpg.crown.npc.Conversation;
import com.customrpg.crown.quest.QuestScript.*;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

import java.util.List;

/**
 * The main quest: forty steps from waking up at the star spring to coming home. The map data says what they are,
 * {@link QuestScript} what they bring. Progress is written to disk before a reward is paid, so nothing is ever paid twice.
 */
public final class QuestService implements CrownPart, Conversation, Listener {
    /** Flags in the progress of a player: a gift still to be chosen, a character heard halfway, talent points handed over early, a scene that is over. */
    private static final String CHOICE = "main.choose.", HEARD = "main.heard.", GIFT = "main.gift.", PLAYED = "main.played.";
    private static final int ARROWS = 64;
    private static final double NEAR = 7;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Narrator narrator;
    private final PickMenu picks;
    private final Guide guide;
    private final Journal journal;
    private final QuestPanel panel;
    private QuestScript script;

    public QuestService(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin;
        this.crown = crown;
        narrator = new Narrator(plugin);
        picks = new PickMenu(plugin);
        guide = new Guide(plugin, crown);
        journal = new Journal(plugin, crown);
        journal.add("help", 10, new Lessons(crown));
        panel = new QuestPanel(plugin, crown);
    }
    @Override public void start() {
        read();
        guide.start();
        plugin.getSidebar().section("main", 10, panel::lines);
        crown.npcs().offer(0, this);
        for (Listener listener : listeners()) plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        crown.command().add("quest", "quest <玩家> <步驟>", (sender, arguments) -> {
            Player player = arguments.isEmpty() ? null : plugin.getServer().getPlayerExact(arguments.get(0));
            int last = crown.data().lastStep() + 1;
            if (player == null || arguments.size() < 2 || !arguments.get(1).matches("\\d{1,3}") || Integer.parseInt(arguments.get(1)) < 1 || Integer.parseInt(arguments.get(1)) > last) {
                sender.sendMessage(Component.text("用法：/crown quest <玩家> <步驟 1～" + last + ">　" + last + " 代表主線已完成", NamedTextColor.RED));
                return;
            }
            set(player, Integer.parseInt(arguments.get(1)));
            sender.sendMessage(Component.text(player.getName() + " 現在在主線第 " + arguments.get(1) + " 步。", NamedTextColor.GREEN));
        }, arguments -> arguments.size() < 2 ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList() : List.of());
    }
    @Override public void shutdown() {
        listeners().forEach(HandlerList::unregisterAll);
        plugin.getSidebar().remove("main");
        guide.shutdown();
        journal.clear();
    }
    private List<Listener> listeners() { return List.of(this, picks); }
    @Override public void reload() { read(); guide.reload(); }
    private void read() {
        script = new QuestScript(crown.world().read("crown/quests.yml"), crown.data().lastStep());
        script.problems().forEach(problem -> plugin.getLogger().warning("[Crown] " + problem));
        var unknown = script.items().stream().filter(ref -> !plugin.getItemRefs().known(ref)).toList();
        if (!unknown.isEmpty()) plugin.getLogger().warning("[Crown] quests.yml：沒有這些東西，先跳過：" + String.join(", ", unknown));
    }

    // ---- what a player is doing

    public QuestScript script() { return script; }
    public Narrator narrator() { return narrator; }
    /** Compass, arrow and marker. */
    public Guide guide() { return guide; }
    /** The book behind /quest, to which other features add their pages. */
    public Journal journal() { return journal; }
    /** Null when the story is over. */
    public Step step(Player player) { return crown.data().step(crown.progress().of(player).step()); }
    public boolean finished(Player player) { return step(player) == null; }
    /** The goal in one sentence. While a condition is not met it asks for that instead. */
    public String objective(Player player) {
        Step step = step(player);
        String scene = crown.plays().goal(player);
        return step == null || !scene.isEmpty() ? scene : waiting(player) == Need.NONE ? step.objective() : script.step(step.number()).hint();
    }
    /** What holds this player up although they have already been at the goal. */
    public Need waiting(Player player) {
        Step step = step(player);
        if (step == null) return Need.NONE;
        Extra extra = script.step(step.number());
        var log = crown.progress().of(player);
        boolean arrived = log.has(HEARD + step.number()) || log.has(GIFT + step.number());
        return arrived && !met(player, extra.need()) ? extra.need() : Need.NONE;
    }
    /** Whether the scene of this step is this player's to play now. Where the step is a talk, the first half of that comes before it. */
    public boolean called(Player player) {
        Step step = step(player);
        var log = crown.progress().of(player);
        return crown.plays().covers(step) && (step.goal() == Goal.KILL || log.has(HEARD + step.number()) && !log.has(PLAYED + step.number()));
    }
    /** Nothing holds this player up any more. */
    private boolean ready(Player player, Step step) {
        return met(player, script.step(step.number()).need()) && (!crown.plays().covers(step) || crown.progress().of(player).has(PLAYED + step.number()));
    }
    private boolean met(Player player, Need need) {
        return switch (need) {
            case NONE -> true;
            case RACE -> plugin.getRaceManager().hasRace(player);
            case TALENT -> plugin.getTalentManager().getPlayerTalents(player).getTotalPointsSpent() > 0;
        };
    }

    // ---- how steps end

    @Override public void second() {
        for (Player player : crown.world().world().getPlayers()) {
            Step step = step(player);
            if (step == null || step.goal() != Goal.REACH || player.isDead()) continue;
            Location at = player.getLocation();
            if (step.target().distance(at.getX(), at.getZ()) <= step.radius() && Math.abs(at.getY() - step.target().y()) < 8) arrive(player, step);
        }
        guide.second();
    }
    private void arrive(Player player, Step step) {
        Extra extra = script.step(step.number());
        if (extra.gift() > 0 && !met(player, extra.need()) && crown.progress().of(player).mark(GIFT + step.number())) {
            crown.progress().save(player.getUniqueId());
            plugin.getTalentManager().givePoints(player, extra.gift());
            announce(player);
        }
        if (met(player, extra.need())) complete(player, step);
    }
    @EventHandler public void onSlain(MobSlainEvent event) {
        String area = CrownTags.area(event.mob());
        for (Player player : event.credited()) {
            Step step = step(player);
            if (step == null) continue;
            if (step.goal() == Goal.KILL && step.area().equals(area) && !crown.plays().covers(step)) count(player, step);
            else if (step.goal() == Goal.BOSS && event.id().equals("boss_" + step.boss())) complete(player, step);
        }
    }
    private void count(Player player, Step step) {
        var log = crown.progress().of(player);
        log.count(log.count() + 1);
        if (log.count() >= step.count()) { complete(player, step); return; }
        player.playSound(player.getLocation(), "entity.experience_orb.pickup", .4f, 1 + .6f * log.count() / step.count());
    }
    @Override public boolean talk(Player player, String npc) {
        if (owed(player, npc)) { choose(player); return true; }
        Step step = step(player);
        if (step == null || step.goal() != Goal.TALK || !step.npc().equals(npc)) return false;
        var log = crown.progress().of(player);
        String heard = HEARD + step.number();
        int before = crown.plays().covers(step) ? crown.plays().book().of(step.number()).before() : script.step(step.number()).before();
        if (ready(player, step))
            crown.npcs().say(player, npc, step.dialogue().subList(log.has(heard) ? before : 0, step.dialogue().size()), () -> complete(player, step));
        else crown.npcs().say(player, npc, step.dialogue().subList(0, before), () -> { if (log.step() == step.number() && log.mark(heard)) announce(player); });
        return true;
    }
    /** Half of the people of the story also keep a shop. Whoever is sent to them came for the story; a gift can wait. */
    @Override public boolean pressing(Player player, String npc) { return !owed(player, npc) && sign(player, npc).compareTo(Sign.NEW) >= 0; }
    @Override public String topic(Player player, String npc) { return owed(player, npc) ? "我來拿你說好要給的東西。" : "◆ " + step(player).title(); }
    @Override public Sign sign(Player player, String npc) {
        if (owed(player, npc)) return Sign.READY;
        Step step = step(player);
        if (step == null || step.goal() != Goal.TALK || !step.npc().equals(npc)) return Sign.NONE;
        if (crown.progress().of(player).has(HEARD + step.number())) return ready(player, step) ? Sign.READY : Sign.TALK;
        // Somebody who comes back from a fight has something to report; otherwise there is news to hear.
        Step before = crown.data().step(step.number() - 1);
        return before != null && (before.goal() == Goal.KILL || before.goal() == Goal.BOSS) ? Sign.READY : Sign.NEW;
    }

    /**
     * Somebody has played the scene of this step to its end.
     * @param lines what is told then
     */
    public void played(Player player, int number, List<String> lines) {
        Step step = step(player);
        if (step == null || step.number() != number) return;
        if (step.goal() == Goal.KILL) { complete(player, step, lines.isEmpty() ? step.done() : lines); return; }
        if (!crown.progress().of(player).mark(PLAYED + number)) return;
        crown.progress().save(player.getUniqueId());
        narrator.later(player, narrator.tell(player, lines, 0), () -> {
            if (step(player) != step) return;
            // Whoever still stands before the one who asked for it hears the rest at once.
            if (player.getLocation().distance(crown.data().npcs().get(step.npc()).at().in(player.getWorld())) <= NEAR) talk(player, step.npc()); else announce(player);
        });
    }
    private void complete(Player player, Step step) { complete(player, step, step.done()); }
    private void complete(Player player, Step step, List<String> lines) {
        var log = crown.progress().of(player);
        if (log.step() != step.number()) return;
        Extra extra = script.step(step.number());
        log.step(step.number() + 1);
        log.unmark(HEARD + step.number());
        log.unmark(PLAYED + step.number());
        crown.plays().forget(player, step.number());
        if (!extra.choose().isEmpty()) log.mark(CHOICE + step.number());
        extra.reward().grant(plugin, player);
        if (extra.compass() && !guide.compass().carried(player)) guide.compass().give(player);
        crown.progress().settle(player);
        player.playSound(player.getLocation(), "entity.player.levelup", .6f, 1.2f);
        plugin.getServer().getPluginManager().callEvent(new StepDoneEvent(player, step));
        if (step.goal() == Goal.TALK) tellParty(player, step);
        int fight = step.goal() == Goal.BOSS ? 70 : 10;
        narrator.later(player, step.goal() == Goal.TALK ? 0 : narrator.tell(player, lines, fight), () -> next(player, step));
    }
    private void next(Player player, Step before) {
        Step step = step(player);
        if (step != null) {
            if (!step.chapter().equals(before.chapter())) {
                narrator.chapter(player, step.chapter(), chapter(step));
                crown.music().once(player, "chapter");
            }
            announce(player);
        }
        if (owing(player) > 0) choose(player); else teach(player, before.number());
    }
    private void teach(Player player, int number) {
        for (String line : script.step(number).lesson()) player.sendMessage(Component.text("　" + line, NamedTextColor.AQUA));
    }
    private void tellParty(Player player, Step step) {
        for (Player member : plugin.getParties().companions(player))
            if (!member.equals(player) && crown.progress().of(member).step() == step.number())
                member.sendMessage(Component.text(player.getName() + " 和" + crown.data().npcs().get(step.npc()).name() + "談完了。換你去聽聽。", NamedTextColor.AQUA));
    }
    /** Puts a player on any step, without rewards. One more than the last means the story is over. */
    public void set(Player player, int number) {
        var log = crown.progress().of(player);
        for (String flag : List.copyOf(log.flags())) if (flag.startsWith(HEARD) || flag.startsWith(CHOICE) || flag.startsWith(PLAYED)) log.unmark(flag);
        for (var plan : crown.plays().book().all()) crown.plays().forget(player, plan.step());
        log.step(Math.clamp(number, 1, crown.data().lastStep() + 1));
        crown.progress().save(player.getUniqueId());
        announce(player);
    }

    /** The star compass has been handed to this player at some time. */
    boolean owns(Player player) {
        return crown.data().steps().stream().anyMatch(step -> script.step(step.number()).compass() && crown.progress().of(player).done(step.number()));
    }
    boolean misses(Player player) { return owns(player) && !guide.compass().carried(player); }

    // ---- gifts to choose from

    /** The oldest step whose gift this player has not chosen yet, or 0. A gift of which nothing exists just now waits for the files to be repaired. */
    public int owing(Player player) {
        return crown.progress().of(player).flags().stream().filter(flag -> flag.startsWith(CHOICE)).mapToInt(flag -> Integer.parseInt(flag.substring(CHOICE.length())))
                .filter(number -> script.step(number).choose().stream().anyMatch(plugin.getItemRefs()::known)).min().orElse(0);
    }
    private boolean owed(Player player, String npc) {
        int number = owing(player);
        return number > 0 && crown.data().step(number).npc().equals(npc);
    }
    /** Opens the gift that waits for this player. */
    public void choose(Player player) {
        int number = owing(player);
        if (number == 0) return;
        var log = crown.progress().of(player);
        picks.open(player, "挑一件帶走", script.step(number).choose(), ref -> {
            if (!log.has(CHOICE + number)) return;
            log.unmark(CHOICE + number);
            plugin.getItemRefs().give(player, ref, 1);
            crown.progress().settle(player);
            player.sendMessage(Component.text("拿到 ", NamedTextColor.GOLD).append(plugin.getItemRefs().create(ref, 1).effectiveName()));
            player.playSound(player.getLocation(), "item.armor.equip_iron", 1, 1);
            // The trainer has nothing to sell to somebody without an emerald, and a bow alone hits nobody.
            if (plugin.getItemRefs().create(ref, 1).getType() == Material.BOW) plugin.getItemRefs().give(player, "vanilla:arrow", ARROWS);
            teach(player, number);
        });
    }

    // ---- telling where to go

    /** The number of a chapter, counted from 0. */
    public int chapter(Step step) {
        return (int) crown.data().steps().stream().filter(s -> s.number() <= step.number()).map(Step::chapter).distinct().count() - 1;
    }
    /** Says in the chat what to do next. */
    public void announce(Player player) {
        Step step = step(player);
        guide.refresh(player);
        if (step == null) { player.sendMessage(Component.text("主線已經走完了。", NamedTextColor.GOLD)); return; }
        player.sendMessage(Component.text("◆ " + step.title(), TextColor.color(0xE8B84B), TextDecoration.BOLD));
        player.sendMessage(Component.text("　" + objective(player), NamedTextColor.WHITE).append(Component.text("　" + step.place(), NamedTextColor.GRAY)));
    }
}
