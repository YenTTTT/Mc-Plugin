package com.customrpg.crown.music;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.music.MusicBook.*;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.utils.Faults;
import com.customrpg.world.Zone;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.function.Function;

/**
 * Music for the story, made of the pieces every client has. Features do not start and stop it, they are asked once a
 * second what they want to hear, so nothing can go on playing after a fight that ended oddly.
 */
public final class Music implements CrownPart, Listener, TabExecutor {
    /** The game has music of its own, in the category MUSIC. Ours lives here, so that one can be stopped without the other. */
    private static final SoundCategory OURS = SoundCategory.RECORDS;
    private static final NamespacedKey OFF = new NamespacedKey("customrpg", "music_off");
    private static final long DUSK = 13000, DAWN = 23000;
    private record Source(int order, Function<Player, String> cue) {}

    private final CustomRPG plugin;
    private final CrownModule crown;
    private final List<Source> sources = new ArrayList<>();
    private final Map<UUID, Deck> decks = new HashMap<>();
    /** What an admin lets somebody listen to. */
    private final Map<UUID, String> samples = new HashMap<>();
    private final Set<String> unknown = new HashSet<>();
    private final Faults faults = new Faults();
    private final Random random = new Random();
    private MusicBook book;
    private long now;

    public Music(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    // ---- for other features

    /**
     * Asks for music as long as the function names a cue of crown/music.yml; null means nothing. Call it in {@code start()}
     * of a part. The smallest order wins. Taken: 0 samples of admins, 10 scenes, 20 bosses, 30 steps of the main quest, 40 world events.
     */
    public void source(int order, Function<Player, String> cue) {
        sources.add(new Source(order, cue));
        sources.sort(Comparator.comparingInt(Source::order));
    }
    /** Plays a short cue one time. It silences the music of the place, never a cue somebody asks for. */
    public void once(Player player, String cue) {
        Deck deck = decks.get(player.getUniqueId());
        Cue piece = deck == null ? null : cue(cue);
        if (piece != null) deck.once(now, piece);
    }
    /** The switch of the player. */
    public boolean on(Player player) { return !player.getPersistentDataContainer().has(OFF); }
    public void on(Player player, boolean on) {
        var data = player.getPersistentDataContainer();
        if (on) data.remove(OFF);
        else {
            data.set(OFF, PersistentDataType.BYTE, (byte) 1);
            forget(player);
        }
    }

    // ---- life

    @Override public void start() {
        read();
        source(0, player -> samples.get(player.getUniqueId()));
        source(10, player -> crown.travel().ending(player) ? "ending" : null);
        source(20, this::boss);
        source(40, player -> {
            var event = plugin.getWorldEventManager() == null ? null : plugin.getWorldEventManager().around(player);
            return event == null ? null : "event." + event.spec().id();
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.command("music", this);
        crown.command().add("music", "music <玩家> <場合|stop>　讓他聽聽看", this::sample, this::samples);
    }
    private void read() {
        book = new MusicBook(crown.world().read(MusicBook.FILE), problem -> plugin.getLogger().warning("[Crown] " + problem));
        unknown.clear();
    }
    @Override public void reload() {
        hush();
        read();
    }
    @Override public void shutdown() {
        HandlerList.unregisterAll(this);
        hush();
        sources.clear();
        samples.clear();
    }
    private void hush() {
        decks.values().forEach(Deck::stop);
        decks.clear();
    }
    private String boss(Player player) {
        var bout = crown.bosses().bout(player);
        if (bout == null) return null;
        String cue = "boss." + bout.boss(), last = cue + MusicBook.LAST;
        return bout.last() && book.cue(last) != null ? last : cue;
    }

    @Override public void second() {
        now++;
        World world = crown.world().world();
        boolean dark = world.getTime() >= DUSK && world.getTime() < DAWN;
        for (Player player : world.getPlayers()) {
            if (!on(player)) continue;
            if (now % 2 == 0) player.stopSound(SoundCategory.MUSIC);
            Deck deck = decks.computeIfAbsent(player.getUniqueId(), id -> new Deck(book, speaker(player), random, now));
            deck.second(now, wanted(player), here(player, deck), dark);
        }
    }
    private Cue wanted(Player player) {
        for (Source source : sources) {
            try {
                String name = source.cue.apply(player);
                Cue cue = name == null ? null : cue(name);
                if (cue != null) return cue;
            } catch (RuntimeException error) { faults.report(plugin.getLogger(), "[Crown] 配樂的第 " + source.order + " 順位出錯，先當作它沒有要播", error); }
        }
        return null;
    }
    private Cue cue(String name) {
        Cue cue = book.cue(name);
        if (cue == null && unknown.add(name)) plugin.getLogger().warning("[Crown] " + MusicBook.FILE + " 的 cues 沒有 " + name + "，這個場合沒有配樂");
        return cue;
    }
    /** A camp has no sound of its own: it belongs to the battlefield or the town around it. */
    private Spot here(Player player, Deck deck) {
        Zone zone = crown.world().zone(player.getLocation());
        return zone.kind() == Zone.Kind.CAMP && deck.spot() != null ? deck.spot() : book.spot(zone);
    }
    private static Deck.Speaker speaker(Player player) {
        return new Deck.Speaker() {
            @Override public void play(String sound, float volume) { player.playSound(player, sound, OURS, volume, 1); }
            @Override public void stop(String sound) { player.stopSound(sound, OURS); }
        };
    }
    private void forget(Player player) {
        Deck deck = decks.remove(player.getUniqueId());
        if (deck != null) deck.stop();
    }

    // ---- what happens to players

    /** The client drops its sounds on these occasions, so everything begins anew. */
    @EventHandler public void onRespawn(PlayerRespawnEvent event) { forget(event.getPlayer()); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        decks.remove(event.getPlayer().getUniqueId());
        samples.remove(event.getPlayer().getUniqueId());
    }
    @EventHandler public void onSlain(MobSlainEvent event) {
        if (event.id().startsWith("boss_")) event.credited().forEach(player -> once(player, "victory"));
    }

    // ---- commands

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] words) {
        if (!(sender instanceof Player player)) { sender.sendMessage("主控台沒有耳朵。"); return true; }
        switch (words.length == 0 ? "" : words[0].toLowerCase(Locale.ROOT)) {
            case "" -> tell(player);
            case "on", "開" -> { on(player, true); say(player, "配樂開了。太大聲就調「唱片機/音符盒」那條音量。", NamedTextColor.GREEN); }
            case "off", "關" -> { on(player, false); say(player, "配樂關了。原版自己的音樂會慢慢回來。", NamedTextColor.GRAY); }
            default -> say(player, "用法：/music [on|off]", NamedTextColor.RED);
        }
        return true;
    }
    private void tell(Player player) {
        if (!on(player)) { say(player, "配樂關著。要聽就打 /music on。", NamedTextColor.GRAY); return; }
        Deck deck = decks.get(player.getUniqueId());
        Track track = deck == null ? null : deck.playing(now);
        if (track == null) say(player, "現在沒有在播。安靜也是曲子的一部分。", NamedTextColor.GRAY);
        else {
            player.sendMessage(Component.text("♪ " + track.title(), NamedTextColor.GOLD).append(Component.text(track.by().isEmpty() ? "" : "　" + track.by(), NamedTextColor.GRAY)));
            if (track.pieces() > 1) say(player, "　" + track.pieces() + " 首裡面的一首。哪一首由你的電腦決定，它沒有說。", NamedTextColor.GRAY);
        }
        say(player, "不想聽：/music off", NamedTextColor.DARK_GRAY);
    }
    private static void say(CommandSender to, String text, NamedTextColor color) { to.sendMessage(Component.text(text, color)); }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] words) {
        return words.length > 1 ? List.of() : List.of("on", "off").stream().filter(word -> word.startsWith(words[0].toLowerCase(Locale.ROOT))).toList();
    }

    private void sample(CommandSender sender, List<String> words) {
        Player player = words.isEmpty() ? null : plugin.getServer().getPlayerExact(words.getFirst());
        String cue = words.size() < 2 ? "" : words.get(1);
        if (player == null || !cue.equals("stop") && book.cue(cue) == null) { say(sender, "用法：/crown music <玩家> <" + String.join("|", book.cues()) + "|stop>", NamedTextColor.RED); return; }
        if (cue.equals("stop")) samples.remove(player.getUniqueId()); else samples.put(player.getUniqueId(), cue);
        say(sender, cue.equals("stop") ? "停了。" : !on(player) ? player.getName() + " 把配樂關掉了，打開才聽得到。" : player.getName() + " 正在聽 " + cue + "。聽夠了打 /crown music " + player.getName() + " stop。", NamedTextColor.GREEN);
    }
    private List<String> samples(List<String> words) {
        if (words.size() < 2) return plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList();
        List<String> cues = new ArrayList<>(book.cues());
        cues.add("stop");
        return words.size() == 2 ? cues : List.of();
    }
}
