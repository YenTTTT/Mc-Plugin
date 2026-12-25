package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.npc.Conversation;
import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

import java.util.*;

/**
 * Who is doing what for whom. A quest is a row of goals; the progress of a player holds the number of the present one and a
 * count for it. Whatever else a goal needs (loads, defenders, things lying about) lives in memory and can be begun again.
 */
public final class Errands implements Conversation, Listener {
    /** A quest a player is busy with, and the goal they have reached. */
    public record Now(SideQuest quest, int index) {
        public Goal goal() { return quest.goals().get(index); }
        public Task task() { return goal().task(); }
    }
    /** What somebody has to say to a player. */
    private record Word(Sign sign, String topic, Runnable speak) {}
    static final TextColor SKY = TextColor.color(0x8FC7E8);
    private static final String DONE = ".done", COUNT = ".n";
    /** Three of them leave home for a while to meet in the ruined city. They are still the same people there. */
    private static final Map<String, String> AWAY = Map.of("queen", "delegate_dawn", "dwarfking", "delegate_deep", "warchief", "delegate_ember");
    /** Stories for people so far above a player are not offered yet. */
    private static final int TOO_YOUNG = 5, RASH = 2;
    private static final double AT_HAND = 12;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Satchel satchel;
    private final Burdens burdens;
    private SideScript script;

    public Errands(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin; this.crown = crown;
        satchel = new Satchel(plugin);
        burdens = new Burdens(plugin, this);
    }
    Burdens burdens() { return burdens; }
    Satchel satchel() { return satchel; }
    CrownModule crown() { return crown; }
    public SideScript script() { return script; }
    void script(SideScript script) { this.script = script; }
    private Progress.Log log(Player player) { return crown.progress().of(player); }

    // ---- what a player is busy with

    public List<Now> active(Player player) {
        List<Now> found = new ArrayList<>();
        for (var quest : script.quests().values()) add(player, quest, found);
        for (var quest : script.boards().taken(log(player))) add(player, quest, found);
        return found;
    }
    private void add(Player player, SideQuest quest, List<Now> found) { Now now = now(player, quest); if (now != null) found.add(now); }
    /** Null when the player is not busy with it. */
    public Now now(Player player, SideQuest quest) {
        int number = log(player).number(quest.key());
        // A quest that was shortened goes on at its last goal.
        return number < 1 ? null : new Now(quest, Math.min(number, quest.goals().size()) - 1);
    }
    boolean still(Player player, Now then) {
        Now now = now(player, then.quest);
        return now != null && now.index == then.index && now.quest.id().equals(then.quest.id());
    }
    public boolean done(Player player, SideQuest quest) { return log(player).has(quest.key() + DONE); }
    public int count(Player player, SideQuest quest) { return log(player).number(quest.key() + COUNT); }
    void count(Player player, SideQuest quest, int value) { log(player).number(quest.key() + COUNT, value); }
    /** Offered to this player right now. */
    public boolean open(Player player, SideQuest quest) {
        var log = log(player);
        return !quest.daily() && log.step() >= quest.step() && log.number(quest.key()) == 0 && !log.has(quest.key() + DONE) && level(player) >= quest.level() - TOO_YOUNG
                && quest.after().stream().allMatch(before -> log.has("side." + before + DONE));
    }
    private int level(Player player) { return plugin.getPlayerStatsManager().getStats(player).getLevel(); }

    // ---- how it goes on

    public void accept(Player player, SideQuest quest) {
        if (now(player, quest) != null || !quest.daily() && !open(player, quest)) return;
        enter(player, quest, 0);
        if (crown.quests().guide().tracking(player)) follow(player, quest);
        player.playSound(player.getLocation(), "item.book.page_turn", 1, 1.1f);
        announce(player, quest);
        if (level(player) < quest.level() - RASH) player.sendMessage(Component.text("　" + quest.level() + " 級再去比較穩。", NamedTextColor.RED));
    }
    private void enter(Player player, SideQuest quest, int index) {
        count(player, quest, 0);
        log(player).number(quest.key(), index + 1);
        crown.progress().save(player.getUniqueId());
        Now now = new Now(quest, index);
        if (now.task() instanceof Carry carry && player.getLocation().distance(in(carry.from())) <= AT_HAND) burdens.begin(player, now);
    }
    /** The present goal is reached. Saying so twice, or too late, changes nothing. @param told the lines of the goal have been spoken already */
    void reached(Player player, Now now, boolean told) {
        if (!still(player, now)) return;
        burdens.drop(player, now.quest);
        boolean followed = followed(player, now.quest);
        int wait = told ? 0 : crown.quests().narrator().tell(player, now.goal().say(), 10);
        if (now.index + 1 >= now.quest.goals().size()) { finish(player, now.quest); return; }
        enter(player, now.quest, now.index + 1);
        if (followed) follow(player, now.quest);
        player.playSound(player.getLocation(), "entity.experience_orb.pickup", .6f, 1.3f);
        crown.quests().narrator().later(player, wait, () -> announce(player, now.quest));
    }
    private void finish(Player player, SideQuest quest) {
        var log = log(player);
        boolean followed = followed(player, quest);
        count(player, quest, 0);
        log.number(quest.key(), 0);
        if (!quest.daily()) log.mark(quest.key() + DONE);
        if (followed) crown.quests().guide().unfollow(player);
        player.sendMessage(Component.text("◇ " + quest.title() + "　完成", SKY, TextDecoration.BOLD));
        quest.reward().grant(plugin, player);
        crown.progress().settle(player);
        player.playSound(player.getLocation(), "entity.player.levelup", .5f, 1.5f);
        plugin.getSidebar().refresh(player);
    }
    /** For administrators: 0 forgets the quest, a number begins that goal, anything larger finishes it. */
    public void set(Player player, SideQuest quest, int number) {
        burdens.drop(player, quest);
        log(player).unmark(quest.key() + DONE);
        if (number > quest.goals().size()) { finish(player, quest); return; }
        if (number > 0) { enter(player, quest, number - 1); follow(player, quest); announce(player, quest); return; }
        log(player).number(quest.key(), 0);
        count(player, quest, 0);
        crown.progress().save(player.getUniqueId());
        if (followed(player, quest)) crown.quests().guide().unfollow(player);
    }
    private void announce(Player player, SideQuest quest) {
        Now now = now(player, quest);
        if (now == null) return;
        player.sendMessage(Component.text("◇ " + quest.title(), SKY, TextDecoration.BOLD));
        var line = Component.text("　" + now.goal().text(), NamedTextColor.WHITE).append(Component.text("　" + now.goal().where(), NamedTextColor.GRAY));
        if (followed(player, quest)) line = line.append(Component.text("　[改追主線]", NamedTextColor.DARK_AQUA).clickEvent(ClickEvent.runCommand("/quest track main")));
        player.sendMessage(line);
    }

    // ---- the compass

    boolean followed(Player player, SideQuest quest) { return crown.quests().guide().followed(player).equals(quest.key()); }
    void follow(Player player, SideQuest quest) {
        Now now = now(player, quest);
        if (now != null) crown.quests().guide().follow(player, quest.key(), now.goal().where(), () -> still(player, now) ? target(player, now) : null);
    }
    Location in(CrownData.Point point) { return point.in(crown.world().world()); }
    private Location npc(Player player, String id) {
        String here = crown.npcs().sees(player, id) ? id : AWAY.getOrDefault(id, id);
        return in(script.places().npc(here));
    }
    /** Where to go for the present goal. */
    Location target(Player player, Now now) {
        return switch (now.task()) {
            case Talk t -> npc(player, t.npc());
            case Bring t -> npc(player, t.npc());
            case Answer t -> npc(player, t.npc());
            case Kill t -> hunt(player, t.area());
            case Elite t -> hunt(player, t.area());
            case Visit t -> in(t.at());
            case Guard t -> in(t.at());
            case Emote t -> in(t.at());
            case Carry t -> burdens.holds(player, now.quest) ? t.to().isEmpty() ? in(t.there()) : npc(player, t.to()) : in(t.from());
            case Find t -> {
                int found = count(player, now.quest);
                Location best = in(t.at().getFirst());
                double least = Double.MAX_VALUE;
                for (int i = 0; i < t.at().size(); i++) {
                    Location spot = in(t.at().get(i));
                    double away = player.getLocation().distanceSquared(spot);
                    if ((found & 1 << i) == 0 && away < least) { best = spot; least = away; }
                }
                yield best;
            }
        };
    }
    private Location hunt(Player player, String area) {
        return crown.data().areas().get(area).points().stream().map(this::in).min(Comparator.comparingDouble(player.getLocation()::distanceSquared)).orElseThrow();
    }
    /** How far the present goal has come, or empty. */
    String progress(Player player, Now now) {
        return switch (now.task()) {
            case Kill t -> count(player, now.quest) + "／" + t.count();
            case Find t -> Integer.bitCount(count(player, now.quest)) + "／" + t.need();
            case Bring t -> satchel.has(player, t.items()) ? "東西齊了" : satchel.missing(player, t.items());
            case Carry t -> burdens.state(player, now.quest);
            default -> "";
        };
    }

    // ---- talking

    @Override public Sign sign(Player player, String npc) { Word word = word(player, npc); return word == null ? Sign.NONE : word.sign; }
    @Override public String topic(Player player, String npc) { Word word = word(player, npc); return word == null ? "聊聊。" : word.topic; }
    @Override public boolean talk(Player player, String npc) {
        Word word = word(player, npc);
        if (word == null) return false;
        word.speak.run();
        return true;
    }
    /** Somebody who waits for news speaks of that first, then of something new, and only then of what is still missing. */
    private Word word(Player player, String here) {
        String npc = AWAY.entrySet().stream().filter(away -> away.getValue().equals(here)).map(Map.Entry::getKey).findFirst().orElse(here);
        Word best = null;
        for (Now now : active(player)) best = better(best, reply(player, npc, here, now));
        for (SideQuest quest : script.quests().values())
            if (quest.from().equals(npc) && open(player, quest)) best = better(best, new Word(Sign.NEW, quest.topic(), () -> offer(player, here, quest)));
        return best;
    }
    private static Word better(Word a, Word b) { return a == null || b != null && b.sign.compareTo(a.sign) > 0 ? b : a; }
    private Word reply(Player player, String npc, String here, Now now) {
        String topic = "「" + now.quest.title() + "」";
        Word ends = switch (now.task()) {
            case Talk t when t.npc().equals(npc) -> new Word(Sign.READY, topic, () -> tell(player, here, now));
            case Carry t when t.to().equals(npc) && burdens.holds(player, now.quest) -> new Word(Sign.READY, topic, () -> tell(player, here, now));
            case Carry t when t.giver().equals(npc) && !burdens.holds(player, now.quest) -> new Word(Sign.READY, topic, () -> burdens.begin(player, now));
            case Bring t when t.npc().equals(npc) -> satchel.has(player, t.items()) ? new Word(Sign.READY, topic, () -> hand(player, here, now, t))
                    : new Word(Sign.TALK, topic, () -> remind(player, here, now.goal().text(), "還缺" + satchel.missing(player, t.items())));
            case Answer t when t.npc().equals(npc) -> new Word(Sign.READY, topic, () -> ask(player, here, now, t));
            default -> null;
        };
        return ends == null && now.quest.from().equals(npc) ? new Word(Sign.TALK, topic, () -> remind(player, here, now.goal().text(), now.goal().where())) : ends;
    }
    private void remind(Player player, String npc, String... lines) {
        crown.npcs().say(player, npc, Arrays.stream(lines).filter(line -> !line.isEmpty()).map(line -> "（" + line + "）").toList(), () -> {});
    }
    private void offer(Player player, String npc, SideQuest quest) {
        crown.npcs().say(player, npc, quest.offer(), () -> crown.npcs().ask(player, npc, List.of(
                new Choice(quest.yes(), "接下「" + quest.title() + "」　建議 " + quest.level() + " 級", () -> accept(player, quest)),
                new Choice(quest.no(), "下次再問也可以", () -> {}))));
    }
    private void tell(Player player, String npc, Now now) {
        crown.npcs().say(player, npc, now.goal().say(), () -> {
            // The load may have fallen off while they were talking.
            if (now.task() instanceof Carry && !burdens.holds(player, now.quest)) return;
            reached(player, now, true);
        });
    }
    private void hand(Player player, String npc, Now now, Bring bring) {
        crown.npcs().say(player, npc, now.goal().say(), () -> {
            if (!still(player, now)) return;
            if (satchel.take(player, bring.items())) reached(player, now, true);
            else player.sendMessage(Component.text("東西剛剛還在你身上。現在不在了。", NamedTextColor.RED));
        });
    }
    private void ask(Player player, String npc, Now now, Answer answer) {
        crown.npcs().say(player, npc, answer.ask(), () -> crown.npcs().ask(player, npc, answer.replies().stream().map(reply -> new Choice(reply.text(), "", () ->
                crown.npcs().say(player, npc, reply.say(), () -> { if (reply.right()) tell(player, npc, now); }))).toList()));
    }

    // ---- fights

    @EventHandler public void onSlain(MobSlainEvent event) {
        String born = CrownTags.area(event.mob());
        for (Player player : event.credited()) for (Now now : active(player)) switch (now.task()) {
            case Kill kill when kill.counts(event.id(), born) -> {
                int count = count(player, now.quest) + 1;
                count(player, now.quest, count);
                if (count >= kill.count()) reached(player, now, false);
                else player.playSound(player.getLocation(), "entity.experience_orb.pickup", .3f, 1 + .6f * count / kill.count());
            }
            case Elite elite when elite.mob().equals(event.id()) -> reached(player, now, false);
            default -> {}
        }
    }
}
