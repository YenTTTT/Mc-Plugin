package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.npc.Conversation.Sign;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * The people of the story: their bodies, what they say, and who may see them. How they look is written in crown/people.yml.
 * Everything offered here is forgotten when the story world stops, so features call {@link #offer} and {@link #add} in their start().
 */
public final class NpcService implements CrownPart, Listener {
    /** One clickable answer. */
    public record Choice(String text, String hover, Runnable chosen) {}
    /** @param guest brought by a feature, not part of the map data */
    private record Role(String id, String name, Location at, Person person, boolean guest) {}
    /** One look of one character; only one of them stands for a player at a time. */
    private record Spot(String npc, int look) {}
    private record Offer(int order, Conversation with) {}
    private record Question(String npc, List<Choice> choices) {}
    private static final double APPEARS = 64, LEAVES = 80, EARSHOT = 8.5;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Map<String, Role> roles = new LinkedHashMap<>();
    private final Map<Spot, Actor> stage = new HashMap<>();
    private final List<Offer> offers = new ArrayList<>();
    private final Map<UUID, Talk> talks = new HashMap<>();
    private final Map<UUID, Question> questions = new HashMap<>();
    /** Which of the remarks a player hears next. */
    private final Map<UUID, Map<String, Integer>> heard = new HashMap<>();
    private final Parley parley;
    private Answers answers;
    private People people;
    private BukkitTask clock;

    public NpcService(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin;
        this.crown = crown;
        parley = new Parley(plugin, crown);
        answers = new AnswerWindow(plugin);
    }
    @Override public void start() {
        reload();
        offer(50, new Counter());
        offer(100, this::gossip);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(parley, plugin);
        plugin.getMonsterCombat().spare(this::leftAlone);
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().deeds(parley::acted);
        clock = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
        crown.command().add("npc", "npc <代號>　走到他面前", (sender, arguments) -> {
            Role role = arguments.isEmpty() ? null : roles.get(arguments.get(0));
            if (!(sender instanceof Player player) || role == null) { sender.sendMessage(Component.text("用法：/crown npc <代號>", NamedTextColor.RED)); return; }
            double facing = Math.toRadians(role.at.getYaw());
            player.teleport(role.at.clone().add(-Math.sin(facing) * 2.5, 0, Math.cos(facing) * 2.5).setDirection(new org.bukkit.util.Vector(Math.sin(facing), 0, -Math.cos(facing))));
        }, arguments -> arguments.size() < 2 ? List.copyOf(roles.keySet()) : List.of());
    }
    @Override public void shutdown() {
        if (clock != null) { clock.cancel(); clock = null; }
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(parley);
        parley.clear();
        List.copyOf(talks.values()).forEach(Talk::close);
        stage.values().forEach(Actor::remove);
        talks.clear(); questions.clear(); stage.clear(); roles.clear(); offers.clear(); heard.clear();
    }
    /** Dresses everybody of the map anew. Guests of other features stay as they are. */
    @Override public void reload() {
        people = new People(crown.world().read("crown/people.yml"));
        people.problems().forEach(problem -> plugin.getLogger().warning("[Crown] " + problem));
        List.copyOf(roles.values()).stream().filter(role -> !role.guest).forEach(role -> dismiss(role.id));
        for (var npc : crown.data().npcs().values())
            roles.put(npc.id(), new Role(npc.id(), npc.name(), npc.at().in(crown.world().world()), people.of(npc.id()).saying(npc.idle()), false));
    }

    // ---- for other features

    /** @param order the main quest has 0, side quests 10, roadside encounters 20, shops 50, idle talk 100 */
    public void offer(int order, Conversation conversation) {
        offers.removeIf(offer -> offer.with == conversation);
        offers.add(new Offer(order, conversation));
        offers.sort(Comparator.comparingInt(Offer::order));
    }
    /**
     * Lets a character speak line by line; a click skips ahead. Then runs the rest, unless the player walked away.
     * Lines in （brackets） tell what happens. An id without a body speaks in the chat only.
     */
    public void say(Player player, String npc, List<String> lines, Runnable after) {
        hush(player);
        if (lines.isEmpty()) { after.run(); return; }
        Actor actor = actor(player, npc);
        var person = actor != null ? actor.person : roles.containsKey(npc) ? roles.get(npc).person : people.of(npc);
        if (actor != null) actor.sign(player, Sign.NONE);
        talks.put(player.getUniqueId(), new Talk(plugin, player, npc, name(npc), actor, person, lines, after));
    }
    /** Shows answers to choose from. They fade when the player walks away or talks to somebody else. */
    public void ask(Player player, String npc, List<Choice> choices) {
        Talk before = talks.get(player.getUniqueId());
        String said = before != null && before.npc.equals(npc) ? before.line() : "";
        hush(player);
        if (choices.isEmpty()) return;
        var question = new Question(npc, List.copyOf(choices));
        questions.put(player.getUniqueId(), question);
        answers.show(player, name(npc), said.isEmpty() ? Component.empty() : Component.text(said), question.choices, number -> answer(player, question, number));
    }
    private void answer(Player player, Question question, int number) {
        if (!player.isOnline() || number < 0 || number >= question.choices.size()) return;
        if (questions.get(player.getUniqueId()) != question || away(player, question.npc)) { player.sendMessage(Component.text("那句話已經過去了。", NamedTextColor.GRAY)); return; }
        questions.remove(player.getUniqueId());
        Choice choice = question.choices.get(number);
        player.sendMessage(Component.text("你　" + choice.text(), NamedTextColor.GRAY));
        choice.chosen().run();
    }
    /** Puts a character who is not part of the map data into the world, such as a traveller at the roadside. Removed with {@link #dismiss}. */
    public void add(String id, String name, Location at, String idle) { add(id, name, at, people.of(id).saying(idle)); }
    /** The same with a look of its own, read by {@link People#read}. */
    public void add(String id, String name, Location at, Person person) {
        if (roles.containsKey(id)) dismiss(id);
        roles.put(id, new Role(id, name, at.clone(), person, true));
    }
    public void dismiss(String id) {
        Role role = roles.remove(id);
        if (role == null) return;
        stage.entrySet().removeIf(entry -> {
            if (!entry.getKey().npc.equals(id)) return false;
            entry.getValue().remove();
            return true;
        });
        List.copyOf(talks.values()).stream().filter(talk -> talk.npc.equals(id)).forEach(talk -> hush(talk.player));
    }
    /** The body of a character, or null while its chunk is asleep. */
    public Entity body(String npc) { return stage.values().stream().filter(actor -> actor.id.equals(npc) && actor.alive()).map(Actor::body).findFirst().orElse(null); }
    /** The character an entity belongs to, or null. */
    public String who(Entity entity) { return entity.getPersistentDataContainer().get(Actor.NPC, PersistentDataType.STRING); }
    /** Reader of the looks in crown/people.yml. */
    public People people() { return people; }
    /** True while this character is part of the story of that player. */
    public boolean sees(Player player, String npc) {
        Role role = roles.get(npc);
        return role != null && role.person.figures().stream().anyMatch(figure -> figure.seen().contains(step(player)));
    }
    public boolean talking(Player player) { return talks.containsKey(player.getUniqueId()); }
    /** True while this player is in the middle of a talk, a gift or a purchase. Monsters wait until it is over. */
    public boolean leftAlone(Player player) { return parley.holds(player); }
    /** Breaks off whatever is being said or asked. */
    public void hush(Player player) {
        questions.remove(player.getUniqueId());
        Talk talk = talks.remove(player.getUniqueId());
        if (talk != null) talk.close();
    }
    /** How answers are shown. Tests bring their own. */
    public void answers(Answers answers) { this.answers = answers; }

    private int step(Player player) { return crown.progress().of(player).step(); }
    private Component name(String npc) {
        Role role = roles.get(npc);
        return role == null ? Component.text(npc) : Component.text(role.name, role.person.side().color);
    }
    /** The body this player sees. */
    private Actor actor(Player player, String npc) {
        Role role = roles.get(npc);
        if (role == null) return null;
        var looks = role.person.figures();
        for (int i = 0; i < looks.size(); i++)
            if (looks.get(i).seen().contains(step(player)) && stage.get(new Spot(npc, i)) instanceof Actor actor && actor.alive()) return actor;
        return null;
    }

    // ---- bodies come and go

    @Override public void second() {
        List<Player> players = crown.world().world().getPlayers().stream().filter(player -> player.getGameMode() != GameMode.SPECTATOR).toList();
        for (Role role : List.copyOf(roles.values())) for (int i = 0; i < role.person.figures().size(); i++) stand(role, i, players);
        for (var question : List.copyOf(questions.entrySet())) {
            Player player = plugin.getServer().getPlayer(question.getKey());
            if (player == null || away(player, question.getValue().npc)) questions.remove(question.getKey());
        }
    }
    private void stand(Role role, int look, List<Player> players) {
        Figure figure = role.person.figures().get(look);
        Spot spot = new Spot(role.id, look);
        List<Player> allowed = players.stream().filter(player -> figure.seen().contains(step(player))).toList();
        double nearest = allowed.stream().mapToDouble(player -> player.getLocation().distance(role.at)).min().orElse(Double.MAX_VALUE);
        Actor actor = stage.get(spot);
        if (actor != null && (!actor.alive() || nearest > LEAVES)) { actor.remove(); stage.remove(spot); actor = null; }
        if (actor == null && nearest <= APPEARS && role.at.getWorld().isPositionLoaded(role.at)) stage.put(spot, actor = new Actor(plugin, role.id, role.name, settled(role.at), role.person, figure));
        if (actor != null) actor.second(allowed, listening(role.id), player -> strongest(player, role.id));
    }
    /** The map data only knows whole blocks. Who is put onto a slab stands on it, not in it. */
    private static Location settled(Location at) {
        var ground = at.getBlock();
        if (ground.isPassable()) return at;
        double top = ground.getBoundingBox().getMaxY();
        Location on = at.clone();
        if (top > at.getY() && top < at.getY() + 1) on.setY(top);
        return on;
    }
    private Set<UUID> listening(String npc) {
        Set<UUID> found = new HashSet<>();
        talks.forEach((player, talk) -> { if (talk.npc.equals(npc)) found.add(player); });
        return found;
    }
    private Sign strongest(Player player, String npc) {
        Sign best = Sign.NONE;
        for (Offer offer : offers) if (offer.with.sign(player, npc).compareTo(best) > 0) best = offer.with.sign(player, npc);
        return best;
    }
    private void tick() {
        parley.tick(2, player -> talks.containsKey(player) || questions.containsKey(player));
        for (Talk talk : List.copyOf(talks.values())) {
            if (talks.get(talk.player.getUniqueId()) != talk) continue;
            if (!talk.player.isOnline() || talk.player.isDead()) hush(talk.player);
            else if (away(talk.player, talk.npc)) {
                hush(talk.player);
                talk.player.sendMessage(Component.text("你走開了。話只講到一半。", NamedTextColor.GRAY, TextDecoration.ITALIC));
            } else {
                talk.tick();
                if (talk.over()) talks.remove(talk.player.getUniqueId(), talk);
            }
        }
        for (Actor actor : stage.values()) actor.tick(talks.values().stream().filter(talk -> talk.npc.equals(actor.id)).map(talk -> talk.player).findFirst().orElse(null));
    }
    private boolean away(Player player, String npc) {
        Role role = roles.get(npc);
        return role != null && (!player.getWorld().equals(role.at.getWorld()) || player.getLocation().distance(role.at) > EARSHOT + role.person.figures().getFirst().width());
    }

    // ---- a click

    private void meet(Player player, String npc) {
        Talk talk = talks.get(player.getUniqueId());
        if (talk != null && talk.npc.equals(npc)) {
            parley.open(player);
            talk.skip();
            if (talk.over()) talks.remove(player.getUniqueId(), talk);
            return;
        }
        if (player.getGameMode() == GameMode.SPECTATOR || away(player, npc)) return;
        parley.open(player);
        var news = offers.stream().map(Offer::with).filter(with -> with.sign(player, npc) != Sign.NONE).toList();
        if (news.size() > 1 && news.stream().noneMatch(with -> with.pressing(player, npc) && with.talk(player, npc))) {
            ask(player, npc, news.stream().map(with -> new Choice(with.topic(player, npc), "", () -> with.talk(player, npc))).toList());
            return;
        }
        if (news.size() <= 1) for (Offer offer : List.copyOf(offers)) if (offer.with.talk(player, npc)) return;
    }
    /** A line of their own, another one with every click. Who has finished the story hears thanks. */
    private boolean gossip(Player player, String npc) {
        Role role = roles.get(npc);
        if (role == null) return false;
        var lines = step(player) > crown.data().lastStep() && !role.person.thanks().isEmpty() ? role.person.thanks() : role.person.remarks();
        if (lines.isEmpty()) return false;
        int turn = heard.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).merge(npc, 1, Integer::sum) - 1;
        say(player, npc, List.of(lines.get(turn % lines.size())), () -> {});
        return true;
    }
    /** What somebody sells. */
    private final class Counter implements Conversation {
        @Override public boolean talk(Player player, String npc) {
            String shop = plugin.getShops().of(npc);
            return shop != null && plugin.getShops().open(player, shop);
        }
        @Override public Sign sign(Player player, String npc) { return plugin.getShops().of(npc) == null ? Sign.NONE : Sign.SHOP; }
    }
    @EventHandler public void onClick(PlayerInteractEntityEvent event) {
        String npc = who(event.getRightClicked());
        if (npc == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) meet(event.getPlayer(), npc);
    }
    @EventHandler public void onTouch(PlayerInteractAtEntityEvent event) { if (who(event.getRightClicked()) != null) event.setCancelled(true); }
    @EventHandler public void onDress(PlayerArmorStandManipulateEvent event) { if (who(event.getRightClicked()) != null) event.setCancelled(true); }
    /** Hitting somebody in this village only gets their attention. */
    @EventHandler public void onHit(PrePlayerAttackEntityEvent event) {
        String npc = who(event.getAttacked());
        if (npc == null) return;
        event.setCancelled(true);
        meet(event.getPlayer(), npc);
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onDamage(EntityDamageEvent event) { if (who(event.getEntity()) != null) event.setCancelled(true); }
    @EventHandler public void onTarget(EntityTargetEvent event) { if (event.getTarget() != null && who(event.getTarget()) != null) event.setCancelled(true); }
    @EventHandler public void onTransform(EntityTransformEvent event) { if (who(event.getEntity()) != null) event.setCancelled(true); }
    @EventHandler public void onLeash(PlayerLeashEntityEvent event) { if (who(event.getEntity()) != null) event.setCancelled(true); }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        hush(event.getPlayer());
        parley.forget(event.getPlayer());
        heard.remove(event.getPlayer().getUniqueId());
        stage.values().forEach(actor -> actor.forget(event.getPlayer().getUniqueId()));
    }
}
