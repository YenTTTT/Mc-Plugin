package com.customrpg.party;

import com.customrpg.CustomRPG;
import com.customrpg.party.PartyService.Outcome;
import com.customrpg.party.PartyService.Party;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** {@code /party}: everything players say to their party and hear from it. */
public final class PartyDesk implements CommandExecutor, TabCompleter, Listener {
    static final TextColor GOLD = TextColor.color(0xE8B84B), GROUP = TextColor.color(0x9BD3FF);
    private static final List<String> WORDS = List.of("invite", "accept", "decline", "leave", "kick", "lead", "chat", "glow", "list");

    private final CustomRPG plugin;
    private final PartyService parties;
    private final PartyMenu menu;
    private final PartyLights lights;
    private final PartyBook book;
    /** Read by the chat, which does not run on the main thread. */
    private final Set<UUID> whispering = ConcurrentHashMap.newKeySet();
    private int beat;

    public PartyDesk(CustomRPG plugin, PartyService parties) {
        this.plugin = plugin;
        this.parties = parties;
        menu = new PartyMenu(plugin, parties, this);
        lights = new PartyLights(plugin, parties);
        book = new PartyBook(plugin, parties);
    }
    public void start() {
        plugin.getSidebar().section("party", 5, new PartyPanel(plugin, parties)::lines);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(menu, plugin);
        plugin.command("party", this);
        book.open();
        plugin.getServer().getOnlinePlayers().forEach(parties::back);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
    }
    public void shutdown() {
        lights.clear();
        whispering.clear();
        book.save();
        parties.clear();
    }
    private void tick() {
        lights.tick();
        if (++beat % 10 != 0) return;
        for (var gone : parties.expire()) {
            tell(gone.others(), gone.name() + " 五分鐘沒回來，位子先讓出來了。", NamedTextColor.GRAY);
            settle(gone.others());
        }
        book.save();
    }

    // ---- the command
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("主控台沒有朋友。只有玩家可以組隊。"); return true; }
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        String rest = args.length < 2 ? "" : String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        switch (word) {
            case "" -> menu.open(player);
            case "invite" -> { if (named(player, rest, word)) invite(player, plugin.getServer().getPlayerExact(rest)); }
            case "accept" -> accept(player, rest);
            case "decline" -> decline(player, rest);
            case "leave" -> leave(player);
            case "kick" -> { if (named(player, rest, word)) kick(player, member(player, rest)); }
            case "lead" -> { if (named(player, rest, word)) lead(player, member(player, rest)); }
            case "chat", "c" -> { if (rest.isBlank()) toggleChat(player); else speak(player, Component.text(rest)); }
            case "glow" -> glow(player);
            case "list", "info" -> list(player);
            default -> say(player, "用法：/party [" + String.join("|", WORDS) + "]", NamedTextColor.RED);
        }
        return true;
    }
    private static boolean named(Player player, String name, String word) {
        if (name.isBlank()) say(player, "要說是誰：/party " + word + " <名字>", NamedTextColor.RED);
        return !name.isBlank();
    }
    private UUID member(Player player, String name) {
        Party party = parties.of(player.getUniqueId());
        return party == null ? null : party.members().stream().filter(id -> party.name(id).equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    void invite(Player player, Player to) {
        if (to == null || !to.equals(player) && !player.canSee(to)) { say(player, "找不到這個人。名字要打完整，而且他要在線上。", NamedTextColor.RED); return; }
        Outcome outcome = parties.invite(player, to);
        if (outcome != Outcome.DONE) {
            say(player, switch (outcome) {
                case SELF -> "你已經跟自己一隊了，從出生那天起。";
                case NOT_LEADER -> "只有隊長能邀人。";
                case FULL -> "隊伍滿了，最多 " + PartyService.MAX_MEMBERS + " 個人。";
                case TAKEN -> to.getName() + " 已經有隊伍了。";
                default -> "已經問過 " + to.getName() + " 了。給他一點時間想。";
            }, NamedTextColor.RED);
            return;
        }
        say(player, "問了 " + to.getName() + "。一分鐘內有效。", NamedTextColor.GREEN);
        to.sendMessage(Component.text(player.getName(), GOLD).append(Component.text(" 想跟你組隊。　", NamedTextColor.WHITE))
                .append(button("［好］", NamedTextColor.GREEN, "加入他的隊伍", "/party accept " + player.getName()))
                .append(button("　［下次］", NamedTextColor.GRAY, "他會知道的", "/party decline " + player.getName())));
        to.playSound(to.getLocation(), "block.note_block.bell", .7f, 1.2f);
    }
    private static Component button(String text, TextColor color, String hover, String command) {
        return Component.text(text, color).hoverEvent(HoverEvent.showText(Component.text(hover))).clickEvent(ClickEvent.runCommand(command));
    }
    /** The one who is named, or whoever asked last. */
    private Player inviter(Player player, String name) {
        if (!name.isBlank()) return plugin.getServer().getPlayerExact(name);
        var open = parties.inviters(player.getUniqueId());
        return open.isEmpty() ? null : plugin.getServer().getPlayer(open.getLast());
    }
    void accept(Player player, String name) {
        Player from = inviter(player, name);
        switch (from == null ? Outcome.NO_INVITATION : parties.accept(player, from)) {
            case DONE -> {
                tell(parties.of(player.getUniqueId()).members(), player.getName() + " 加入隊伍。", NamedTextColor.GREEN);
                for (Player member : parties.members(player)) member.playSound(member.getLocation(), "block.note_block.chime", .7f, 1.4f);
            }
            case IN_PARTY -> say(player, "你已經有隊伍了。先 /party leave。", NamedTextColor.RED);
            case FULL -> say(player, "慢了一步，隊伍滿了。", NamedTextColor.RED);
            default -> say(player, "沒有還算數的邀請。", NamedTextColor.RED);
        }
    }
    void decline(Player player, String name) {
        Player from = inviter(player, name);
        if (from == null || !parties.decline(player.getUniqueId(), from.getUniqueId())) { say(player, "沒有還算數的邀請。", NamedTextColor.RED); return; }
        say(player, "你說了下次。", NamedTextColor.GRAY);
        say(from, player.getName() + " 說下次。", NamedTextColor.GRAY);
    }
    void leave(Player player) {
        Party party = parties.of(player.getUniqueId());
        if (party == null) { say(player, "你沒有隊伍可以離開。", NamedTextColor.RED); return; }
        part(party, player.getUniqueId(), "你離開了隊伍。", player.getName() + " 離開了隊伍。");
    }
    void kick(Player player, UUID member) {
        Party party = parties.of(player.getUniqueId());
        Outcome outcome = parties.rules(player.getUniqueId(), member);
        if (outcome == Outcome.DONE) part(party, member, "你被請出隊伍了。", party.name(member) + " 被請出隊伍。");
        else refuse(player, outcome, "請自己出去的話，用 /party leave。");
    }
    /** Takes somebody out and tells both sides. The members are read before the party may dissolve. */
    private void part(Party party, UUID leaving, String toThem, String toOthers) {
        var others = new LinkedHashSet<>(party.members());
        others.remove(leaving);
        UUID leader = party.leader();
        parties.leave(leaving);
        tell(List.of(leaving), toThem, NamedTextColor.GRAY);
        tell(others, toOthers, NamedTextColor.GRAY);
        forget(leaving);
        settle(others);
        if (others.size() > 1 && !party.leader().equals(leader)) announceLeader(party);
    }
    /** Somebody left these people. Who is the last one has no party any more. */
    private void settle(Set<UUID> others) {
        if (others.size() != 1) return;
        others.forEach(this::forget);
        tell(others, "隊伍只剩你一個，就散了。", NamedTextColor.GRAY);
    }
    private void forget(UUID player) {
        whispering.remove(player);
        lights.forget(player);
    }
    private void announceLeader(Party party) { tell(party.members(), party.name(party.leader()) + " 現在是隊長。", GOLD); }
    void lead(Player player, UUID next) {
        Outcome outcome = parties.lead(player.getUniqueId(), next);
        if (outcome == Outcome.DONE) announceLeader(parties.of(next));
        else refuse(player, outcome, "你已經是隊長了。");
    }
    private static void refuse(Player player, Outcome outcome, String self) {
        say(player, outcome == Outcome.SELF ? self : outcome == Outcome.NOT_LEADER ? "這件事只有隊長能做。" : "隊伍裡沒有這個人，或他不在線上。", NamedTextColor.RED);
    }
    void glow(Player player) {
        if (parties.of(player.getUniqueId()) == null) { say(player, "先有隊伍，才有人可以發光。", NamedTextColor.RED); return; }
        say(player, lights.toggle(player) ? "隊友頭上有光了，隔著牆也看得見。只有你看得到。" : "光收起來了。", NamedTextColor.GREEN);
    }
    boolean glowing(Player player) { return lights.on(player); }
    private void list(Player player) {
        Party party = parties.of(player.getUniqueId());
        if (party == null) { say(player, "你一個人。/party invite <名字> 找個伴。", NamedTextColor.GRAY); return; }
        say(player, "隊伍　" + party.members().size() + "／" + PartyService.MAX_MEMBERS, GOLD);
        for (UUID id : party.members()) {
            String more = (id.equals(party.leader()) ? "　隊長" : "") + (parties.away(id) ? "　離線" : "");
            player.sendMessage(Component.text("　" + party.name(id), NamedTextColor.WHITE).append(Component.text(more, NamedTextColor.GRAY)));
        }
    }

    // ---- chat
    void toggleChat(Player player) {
        if (parties.of(player.getUniqueId()) == null) { say(player, "沒有隊伍，說給誰聽？", NamedTextColor.RED); return; }
        boolean on = !whispering.remove(player.getUniqueId());
        if (on) whispering.add(player.getUniqueId());
        say(player, on ? "現在說的話只有隊伍聽得到。再打一次 /party chat 換回來。" : "現在大家都聽得到你說話。", NamedTextColor.GREEN);
    }
    boolean whispers(Player player) { return whispering.contains(player.getUniqueId()); }
    private void speak(Player player, Component text) {
        if (parties.of(player.getUniqueId()) == null) { say(player, "沒有隊伍，說給誰聽？", NamedTextColor.RED); return; }
        Component line = Component.text("隊 ", GROUP).append(Component.text(player.getName() + "　", GOLD)).append(text.colorIfAbsent(GROUP));
        parties.members(player).forEach(member -> member.sendMessage(line));
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true) public void onChat(AsyncChatEvent event) {
        if (!whispers(event.getPlayer())) return;
        event.setCancelled(true);
        Component text = event.message();
        plugin.getServer().getScheduler().runTask(plugin, () -> speak(event.getPlayer(), text));
    }

    // ---- the connection
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Party party = parties.of(id);
        UUID leader = party == null ? null : party.leader();
        parties.quit(id);
        forget(id);
        if (party == null) return;
        var others = new LinkedHashSet<>(party.members());
        others.remove(id);
        tell(others, event.getPlayer().getName() + " 離線了。位子留五分鐘。", NamedTextColor.GRAY);
        if (!party.leader().equals(leader)) tell(others, party.name(party.leader()) + " 現在是隊長。", GOLD);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (parties.back(player)) tell(parties.of(player.getUniqueId()).members(), player.getName() + " 回來了。", NamedTextColor.GREEN);
    }

    private void tell(Collection<UUID> people, String text, TextColor color) {
        people.stream().map(plugin.getServer()::getPlayer).filter(Objects::nonNull).forEach(player -> say(player, text, color));
    }
    private static void say(Player player, String text, TextColor color) { player.sendMessage(Component.text(text, color)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        List<String> all = args.length == 1 ? WORDS : args.length != 2 ? List.of() : switch (args[0].toLowerCase(Locale.ROOT)) {
            case "invite" -> plugin.getServer().getOnlinePlayers().stream().filter(other -> !other.equals(player) && player.canSee(other) && parties.of(other.getUniqueId()) == null).map(Player::getName).toList();
            case "accept", "decline" -> parties.inviters(player.getUniqueId()).stream().map(plugin.getServer()::getPlayer).filter(Objects::nonNull).map(Player::getName).toList();
            case "kick", "lead" -> {
                Party party = parties.of(player.getUniqueId());
                yield party == null ? List.of() : party.members().stream().filter(id -> !id.equals(player.getUniqueId())).map(party::name).toList();
            }
            default -> List.of();
        };
        String begun = args[args.length - 1].toLowerCase(Locale.ROOT);
        return all.stream().filter(word -> word.toLowerCase(Locale.ROOT).startsWith(begun)).toList();
    }
}
