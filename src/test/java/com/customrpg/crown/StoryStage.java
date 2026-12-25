package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.hud.Sidebar;
import com.customrpg.items.ItemRefs;
import com.customrpg.items.shop.Shops;
import com.customrpg.managers.*;
import com.customrpg.party.PartyService;
import com.customrpg.players.*;
import com.customrpg.races.RaceManager;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.testing.TestItems;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.*;
import org.bukkit.scoreboard.*;
import org.bukkit.util.Vector;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.logging.*;

import static org.mockito.Mockito.*;

/**
 * The story world without a server: the real crown module with its real data, a clock, players who walk and click, and
 * everything the story puts into the world. Events really reach the listeners that are registered.
 */
public final class StoryStage {
    static {
        // Criteria asks the static server for its constants when the class is first used. Here they may stay empty.
        try (var bukkit = mockStatic(Bukkit.class)) { Objects.toString(Criteria.DUMMY); }
    }
    /** Anything in the world. Whatever it is told with a setter, it remembers. */
    public class Body implements Answer<Object> {
        public final UUID id;
        public final Class<?> type;
        public final Map<String, Object> memory = new HashMap<>();
        public final Entity entity;
        public Location at;
        public boolean removed;
        /** Where its legs carry it, and how fast. */
        private Location heading;
        private double pace;
        private final org.bukkit.persistence.PersistentDataContainer data = TestItems.container();
        private final EntityEquipment equipment = mock(EntityEquipment.class);
        private final Map<String, org.bukkit.attribute.AttributeInstance> attributes = new HashMap<>();

        private Body(Class<?> type, Location at, UUID id) {
            this.type = type; this.at = at.clone(); this.id = id;
            entity = (Entity) mock(type, withSettings().stubOnly().defaultAnswer(this));
        }
        public EntityEquipment equipment() { return equipment; }
        /** The text of a display, the name of anything else. */
        public String text() { return memory.get("text") instanceof Component c ? plain(c) : memory.get("customName") instanceof Component c ? plain(c) : ""; }
        @Override public Object answer(InvocationOnMock call) throws Throwable {
            Object[] a = call.getArguments();
            String name = call.getMethod().getName();
            switch (name) {
                case "getLocation": if (a.length == 1) { Location out = (Location) a[0]; out.setWorld(world); out.set(at.getX(), at.getY(), at.getZ()); out.setYaw(at.getYaw()); out.setPitch(at.getPitch()); return out; } return at.clone();
                case "getEyeLocation": return at.clone().add(0, 1.62, 0);
                case "getX": return at.getX(); case "getY": return at.getY(); case "getZ": return at.getZ();
                case "getYaw": return at.getYaw(); case "getPitch": return at.getPitch();
                case "setRotation": at.setYaw((float) a[0]); at.setPitch((float) a[1]); return null;
                case "getWorld": return at.getWorld() == null ? world : at.getWorld(); case "getServer": return server; case "getUniqueId": return id; case "getEntityId": return id.hashCode();
                case "isValid": return !removed; case "isDead": return removed || Boolean.TRUE.equals(memory.get("dead"));
                case "remove": removed = true; return null;
                case "getPathfinder": return pathfinder();
                case "teleport": at = ((Location) a[0]).clone(); return true;
                case "teleportAsync": at = ((Location) a[0]).clone(); return java.util.concurrent.CompletableFuture.completedFuture(true);
                case "getPersistentDataContainer": return data; case "getEquipment": return equipment;
                case "getAttribute": return attributes.computeIfAbsent(String.valueOf(((Keyed) a[0]).getKey()), key -> attribute());
                case "getHeight": return 1.95; case "getWidth": return .6; case "getVelocity": return new Vector();
                case "getScoreboardTags": return Set.of(); case "canUseEquipmentSlot": return true;
                default: break;
            }
            if (name.startsWith("set") && a.length == 1) memory.put(name.substring(3), a[0]);
            else if (a.length == 1 && call.getMethod().getReturnType() == void.class) memory.put(name, a[0]);
            else if (a.length == 0 && (name.startsWith("get") || name.startsWith("is")) && memory.containsKey(name.substring(name.startsWith("is") ? 2 : 3))) return memory.get(name.substring(name.startsWith("is") ? 2 : 3));
            else if (a.length == 0 && memory.containsKey(name)) return memory.get(name);
            return RETURNS_DEFAULTS.answer(call);
        }
        private com.destroystokyo.paper.entity.Pathfinder pathfinder() {
            return mock(com.destroystokyo.paper.entity.Pathfinder.class, withSettings().stubOnly().defaultAnswer(call -> {
                Object[] a = call.getArguments();
                switch (call.getMethod().getName()) {
                    case "moveTo" -> { heading = a[0] instanceof Entity body ? body.getLocation() : a[0] instanceof Location to ? to.clone() : null; pace = a.length > 1 && a[1] instanceof Double fast ? fast : 1; return heading != null; }
                    case "stopPathfinding" -> { heading = null; return null; }
                    case "hasPath" -> { return heading != null; }
                    default -> { return RETURNS_DEFAULTS.answer(call); }
                }
            }));
        }
        /** One tick of walking, straight through whatever may stand there. */
        private void step() {
            if (heading == null || removed) return;
            Vector way = heading.toVector().subtract(at.toVector());
            double stride = .13 * pace;
            if (way.length() <= stride) { at.set(heading.getX(), heading.getY(), heading.getZ()); heading = null; } else at.add(way.normalize().multiply(stride));
        }
    }
    private static org.bukkit.attribute.AttributeInstance attribute() {
        double[] base = {1};
        return mock(org.bukkit.attribute.AttributeInstance.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "getBaseValue", "getValue" -> base[0];
            case "setBaseValue" -> { base[0] = call.getArgument(0); yield null; }
            default -> RETURNS_DEFAULTS.answer(call);
        }));
    }

    /** Beginnings of item names that no file knows just now. */
    public final Set<String> missing = new HashSet<>();
    /** A player: what they read, hold and may see. */
    public final class Hero extends Body {
        public final String name;
        public final Player player;
        public final List<String> chat = new ArrayList<>(), titles = new ArrayList<>(), sounds = new ArrayList<>(), stopped = new ArrayList<>();
        /** Menus of other services that were opened, such as {@code race:elf}. */
        public final List<String> pages = new ArrayList<>();
        /** Everything handed over, as {@code kind:id*n}. */
        public final List<String> bag = new ArrayList<>();
        /** What of the bag a crash would leave: its state when the server last wrote the player down. */
        public List<String> saved = List.of();
        public final Set<UUID> shown = new HashSet<>(), hidden = new HashSet<>();
        public final PlayerStats stats = new PlayerStats();
        public long xp;
        public Inventory menu;
        public Book book;
        public Location compass;
        /** What can be answered right now, and how. */
        public List<String> choices = List.of();
        public java.util.function.IntConsumer reply;
        public String race;
        public boolean online = true, fighting;
        /** What the blows that struck them were worth. */
        public final List<Double> wounds = new ArrayList<>();
        public final Set<String> allowed = new HashSet<>();
        public final ItemStack[] slots = new ItemStack[41];
        private final PlayerInventory inventory = mock(PlayerInventory.class, withSettings().stubOnly().defaultAnswer(this::inventory));

        private Hero(String name, Location at, UUID id) {
            super(Player.class, at, id);
            this.name = name; player = (Player) entity;
        }
        private Object inventory(InvocationOnMock call) throws Throwable {
            switch (call.getMethod().getName()) {
                case "getContents", "getStorageContents": return slots.clone();
                case "getItem": return call.getArgument(0) instanceof Integer slot ? slots[slot] : null;
                case "setItem": if (call.getArgument(0) instanceof Integer slot) slots[slot] = call.getArgument(1); return null;
                case "setStorageContents": { ItemStack[] given = call.getArgument(0); System.arraycopy(given, 0, slots, 0, given.length); return null; }
                case "addItem":
                    for (Object item : call.getArguments()) for (int i = 5; i < 41; i++) if (slots[i] == null) { slots[i] = (ItemStack) item; break; }
                    return new HashMap<Integer, ItemStack>();
                default: return RETURNS_DEFAULTS.answer(call);
            }
        }
        @Override public Object answer(InvocationOnMock call) throws Throwable {
            Object[] a = call.getArguments();
            switch (call.getMethod().getName()) {
                case "getName": return name;
                case "name", "displayName": return Component.text(name);
                case "isOnline", "isConnected": return online;
                case "damage": wounds.add((Double) a[0]); return null;
                case "hasPermission": return allowed.contains(String.valueOf(a[0]));
                case "getGameMode": return memory.getOrDefault("GameMode", GameMode.ADVENTURE);
                case "sendMessage", "sendRichMessage": if (a.length == 1) chat.add(a[0] instanceof Component c ? plain(c) : String.valueOf(a[0]).replaceAll("§.", "")); return null;
                case "showTitle": { Title title = (Title) a[0]; titles.add(plain(title.title()) + " | " + plain(title.subtitle())); return null; }
                case "playSound": sounds.add(String.valueOf(a.length > 1 ? a[1] : a[0])); return null;
                case "stopSound": stopped.add(String.valueOf(a[0])); return null;
                case "openInventory": if (a[0] instanceof Inventory open) menu = open; return null;
                case "closeInventory": menu = null; return null;
                case "saveData": saved = List.copyOf(bag); return null;
                case "getInventory": return inventory;
                case "openBook": if (a[0] instanceof Book open) book = open; return null;
                case "showEntity": shown.add(((Entity) a[1]).getUniqueId()); hidden.remove(((Entity) a[1]).getUniqueId()); return null;
                case "hideEntity": hidden.add(((Entity) a[1]).getUniqueId()); shown.remove(((Entity) a[1]).getUniqueId()); return null;
                case "setCompassTarget": compass = ((Location) a[0]).clone(); return null;
                case "getScoreboard": return memory.getOrDefault("Scoreboard", server.getScoreboardManager().getMainScoreboard());
                default: return super.answer(call);
            }
        }

        // ---- what the player does

        /** Right click on a character, as the client sends it. */
        public void click(String npc) {
            Entity target = things.stream().filter(b -> !b.removed && b.type == Interaction.class && npc.equals(crown.npcs().who(b.entity)) && sees(b)).map(b -> b.entity).findFirst()
                    .orElseThrow(() -> new AssertionError(name + " finds nobody called " + npc));
            call(new PlayerInteractEntityEvent(player, target, EquipmentSlot.HAND));
        }
        /** Goes to a character and talks until everything is said. */
        public void talkTo(String npc) {
            Location at = crownWorld.data().npcs().get(npc).at().in(world);
            walk(at.clone().add(at.getX() > 0 ? 1.5 : -1.5, 0, 1.5));
            tick(40);
            click(npc);
            tick(700);
        }
        /** Right click on anything that can be clicked within reach. */
        public void touch(Body body) {
            if (!sees(body)) throw new AssertionError(name + " does not see that");
            call(new PlayerInteractEntityEvent(player, body.entity, EquipmentSlot.HAND));
        }
        /** The click box nearest to a place. */
        public Body box(Location near) {
            return things.stream().filter(b -> !b.removed && b.type == Interaction.class && sees(b)).min(Comparator.comparingDouble(b -> b.at.distance(near))).orElseThrow();
        }
        public void answer(String start) {
            for (int i = 0; i < choices.size(); i++) if (choices.get(i).startsWith(start)) { int number = i; var how = reply; choices = List.of(); how.accept(number); return; }
            throw new AssertionError("Nobody asked for " + start + " but " + choices);
        }
        public void walk(Location to) { at = to.clone(); at.setWorld(world); }
        public void walk(CrownData.Point to) { walk(to.in(world)); }
        public void slays(String area, int times) { for (int i = 0; i < times; i++) slays("some_monster", area, List.of(player)); }
        public void slays(String mob, String area, List<Player> credited) {
            Body body = new Body(Zombie.class, at, UUID.randomUUID());
            CrownTags.area(body.entity, area);
            call(new MobSlainEvent((LivingEntity) body.entity, mob, mob.startsWith("boss_") ? "BOSS" : "NORMAL", 1, player, List.of(player), credited));
        }
        /** Two clicks: one to look at a gift, one to take it home. */
        public InventoryClickEvent take(int slot) { pick(slot); return pick(slot); }
        /** A click into the open chest menu. */
        public InventoryClickEvent pick(int slot) {
            InventoryView view = mock(InventoryView.class);
            Inventory top = menu;
            when(view.getTopInventory()).thenReturn(top);
            boolean[] cancelled = {false};
            InventoryClickEvent event = mock(InventoryClickEvent.class);
            when(event.getView()).thenReturn(view); when(event.getWhoClicked()).thenReturn(player); when(event.getRawSlot()).thenReturn(slot);
            when(event.getClick()).thenReturn(ClickType.LEFT); when(event.isLeftClick()).thenReturn(true);
            doAnswer(call -> { cancelled[0] = call.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
            when(event.isCancelled()).thenAnswer(call -> cancelled[0]);
            return call(event);
        }
        public boolean sees(Body body) {
            if (hidden.contains(body.id)) return false;
            return !Boolean.FALSE.equals(body.memory.get("VisibleByDefault")) || shown.contains(body.id);
        }
        /** Uses the item in this slot, in the air or on a block. */
        public PlayerInteractEvent use(int slot, Block block) {
            return call(new PlayerInteractEvent(player, block == null ? org.bukkit.event.block.Action.RIGHT_CLICK_AIR : org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                    slots[slot], block, org.bukkit.block.BlockFace.UP, EquipmentSlot.HAND));
        }
        /** Types /quest and what follows. */
        public void quest(String... words) { crown.quests().journal().onCommand(player, null, "quest", words); }
        /** Every page of the open book as plain text. */
        public List<String> read() { return book.pages().stream().map(StoryStage::plain).toList(); }
        public String said() { return String.join("\n", chat); }
        public Progress.Log log() { return crown.progress().of(id); }
    }
    private static final class Task { long due, period; Runnable action; boolean dead; }

    public final CustomRPG plugin = mock(CustomRPG.class, withSettings().stubOnly());
    public final Server server = mock(Server.class, withSettings().stubOnly());
    public final World world;
    public final CombatBalance combat = mock(CombatBalance.class, withSettings().stubOnly());
    public final CrownWorld crownWorld;
    public final CrownModule crown;
    public Sidebar sidebar;
    public final List<Body> things = new ArrayList<>();
    public final List<Hero> heroes = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();
    /** Names of the effects that were started. */
    public final List<String> shown = new ArrayList<>();
    public long now;
    /** Below this height everything is stone; one can stand on it. */
    public int floor = 60;
    private final UUID worldId = UUID.randomUUID();
    private final List<Task> tasks = new ArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Map<UUID, PlayerTalents> talents = new HashMap<>();

    /** @param folder where player files go; the same folder again is a server restart */
    public StoryStage(Path folder) {
        world = mock(World.class, withSettings().stubOnly().defaultAnswer(this::world));
        when(plugin.getLogger()).thenReturn(logger());
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getName()).thenReturn("CustomRPG"); when(plugin.namespace()).thenReturn("customrpg");
        when(plugin.getServer()).thenReturn(server); when(plugin.isEnabled()).thenReturn(true);
        when(plugin.getResource(anyString())).thenAnswer(call -> {
            Path file = Path.of("src/main/resources", call.<String>getArgument(0));
            return Files.isRegularFile(file) ? Files.newInputStream(file) : null;
        });
        when(server.getWorlds()).thenReturn(List.of(world));
        when(server.getWorld(any(UUID.class))).thenAnswer(call -> call.getArgument(0).equals(worldId) ? world : null);
        when(server.getPlayer(any(UUID.class))).thenAnswer(call -> online().stream().filter(p -> p.getUniqueId().equals(call.getArgument(0))).findFirst().orElse(null));
        when(server.getPlayerExact(anyString())).thenAnswer(call -> online().stream().filter(p -> p.getName().equals(call.getArgument(0))).findFirst().orElse(null));
        when(server.getOnlinePlayers()).thenAnswer(call -> online());
        var packs = mock(io.papermc.paper.datapack.DatapackManager.class, withSettings().stubOnly());
        when(packs.getPacks()).thenReturn(List.of());
        when(server.getDatapackManager()).thenReturn(packs);
        when(server.createBlockData(anyString())).thenAnswer(call -> {
            String id = call.<String>getArgument(0).replaceAll("\\[.*", "").replace("minecraft:", "");
            Material material = Material.matchMaterial(id);
            if (material == null || !material.isBlock()) throw new IllegalArgumentException("No such block: " + id);
            return mock(org.bukkit.block.data.BlockData.class, withSettings().stubOnly());
        });
        when(server.createInventory(any(), anyInt(), any(Component.class))).thenAnswer(call -> chest(call.getArgument(0), call.getArgument(1)));
        scheduler();
        events();
        boards();
        services();
        crownWorld = new CrownWorld(plugin);
        when(plugin.getCrownWorld()).thenReturn(crownWorld);
        crownWorld.load();
        crown = new CrownModule(plugin, crownWorld);
        crown.npcs().answers((player, speaker, said, choices, picked) -> {
            Hero hero = of(player);
            hero.choices = choices.stream().map(com.customrpg.crown.npc.NpcService.Choice::text).toList();
            hero.reply = picked;
        });
        when(plugin.getCrownModule()).thenReturn(crown);
    }
    public StoryStage start() { sidebar.start(); crown.start(); return this; }
    /** As when the server stops. */
    public void stop() { crown.shutdown(); sidebar.shutdown(); }
    private List<Player> online() { return heroes.stream().filter(h -> h.online).map(h -> h.player).toList(); }
    private Logger logger() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new java.util.logging.Handler() {
            @Override public void publish(LogRecord entry) {
                if (entry.getLevel().intValue() >= Level.WARNING.intValue()) warnings.add(entry.getMessage());
                if (entry.getThrown() != null) throw new AssertionError(entry.getMessage(), entry.getThrown());
            }
            @Override public void flush() {}
            @Override public void close() {}
        });
        return logger;
    }

    private void services() {
        var stats = mock(PlayerStatsManager.class, withSettings().stubOnly());
        when(stats.getStats(any(Player.class))).thenAnswer(call -> of(call.<Player>getArgument(0)).stats);
        doAnswer(call -> { of(call.<Player>getArgument(0)).xp += call.<Long>getArgument(1); return null; }).when(stats).addExp(any(), anyLong());
        when(plugin.getPlayerStatsManager()).thenReturn(stats);
        var configs = mock(ConfigManager.class, withSettings().stubOnly());
        when(plugin.getConfigManager()).thenReturn(configs);
        when(stats.files()).thenReturn(new com.customrpg.players.PlayerFiles(java.util.logging.Logger.getAnonymousLogger()));
        var races = mock(RaceManager.class, withSettings().stubOnly());
        when(races.hasRace(any())).thenAnswer(call -> of(call.<Player>getArgument(0)).race != null);
        when(races.isPlayerDataAvailable(any())).thenReturn(true);
        when(races.getPlayerRaceId(any(Player.class))).thenAnswer(call -> of(call.<Player>getArgument(0)).race);
        when(plugin.getRaceManager()).thenReturn(races);
        var racePages = mock(com.customrpg.gui.RaceGUI.class, withSettings().stubOnly());
        doAnswer(call -> { of(call.<Player>getArgument(0)).pages.add("race:" + call.getArgument(1)); return null; }).when(racePages).openRace(any(), anyString());
        when(plugin.getRaceGUI()).thenReturn(racePages);
        var talentPages = mock(com.customrpg.gui.TalentTreeGUI.class, withSettings().stubOnly());
        doAnswer(call -> { of(call.<Player>getArgument(0)).pages.add("talents:" + call.getArgument(1)); return null; }).when(talentPages).open(any(), any());
        when(plugin.getTalentTreeGUI()).thenReturn(talentPages);
        var points = mock(TalentManager.class, withSettings().stubOnly());
        when(points.getPlayerTalents(any(Player.class))).thenAnswer(call -> talents(of(call.<Player>getArgument(0))));
        doAnswer(call -> { of(call.<Player>getArgument(0)).stats.addTalentPoints(call.getArgument(1)); return null; }).when(points).givePoints(any(), anyInt());
        when(plugin.getTalentManager()).thenReturn(points);
        var items = mock(ItemRefs.class, withSettings().stubOnly());
        when(items.known(anyString())).thenAnswer(call -> missing.stream().noneMatch(call.<String>getArgument(0)::startsWith));
        when(items.create(anyString(), anyInt())).thenAnswer(call -> {
            String ref = call.getArgument(0);
            // Plain items are written on by menus, so they need a name and a mark of their own.
            Material plain = ref.startsWith("vanilla:") ? Material.matchMaterial(ref.substring(8)) : null;
            return plain != null ? TestItems.of(plain, call.getArgument(1)) : item(ref, call.getArgument(1));
        });
        when(items.give(any(), anyString(), anyInt())).thenAnswer(call -> of(call.<Player>getArgument(0)).bag.add(call.getArgument(1) + "*" + call.getArgument(2)));
        doAnswer(call -> { call.<Player>getArgument(0).getInventory().addItem(call.<ItemStack>getArgument(1)); return null; }).when(items).give(any(), any(ItemStack.class));
        when(plugin.getItemRefs()).thenReturn(items);
        var parties = new PartyService(plugin);
        when(plugin.getParties()).thenReturn(parties);
        when(combat.inCombat(any())).thenAnswer(call -> of(call.<Player>getArgument(0)).fighting);
        when(plugin.getCombatBalance()).thenReturn(combat);
        // Nobody is worth a fight here, so the areas of the map stay empty.
        when(plugin.getMonsterCombat()).thenReturn(mock(com.customrpg.mobs.combat.MonsterCombat.class, withSettings().stubOnly()));
        var hub = mock(com.customrpg.talents.runtime.TalentRuntimes.class, withSettings().stubOnly());
        var ground = mock(com.customrpg.talents.runtime.Targeting.class, withSettings().stubOnly());
        when(ground.ground(any(), anyInt(), anyInt())).thenAnswer(call -> call.<Location>getArgument(0).clone());
        when(hub.targeting()).thenReturn(ground);
        when(hub.fallen()).thenReturn(mock(com.customrpg.talents.runtime.Fallen.class, withSettings().stubOnly()));
        when(plugin.getTalentRuntimes()).thenReturn(hub);
        var mobs = mock(MobManager.class, withSettings().stubOnly());
        var kind = mock(com.customrpg.mobs.MobKind.class, withSettings().stubOnly());
        when(mobs.getMobData(anyString())).thenAnswer(call -> CrownFiles.monsters().contains(call.<String>getArgument(0)) ? kind : null);
        when(plugin.getMobManager()).thenReturn(mobs);
        var shops = mock(Shops.class, withSettings().stubOnly());
        when(plugin.getShops()).thenReturn(shops);
        var effects = mock(com.customrpg.vfx.BukkitVfxService.class, withSettings().stubOnly());
        when(effects.show(any(UUID.class), anyString(), any(), any(), any(), anyInt(), anyInt())).thenAnswer(call -> {
            com.customrpg.vfx.VfxRuntime.Effect effect = call.getArgument(4);
            if (effect.extent() > 32 || effect.duration() > com.customrpg.vfx.VfxRuntime.MAX_DURATION) throw new AssertionError("The runtime refuses " + call.getArgument(1));
            shown.add(call.getArgument(1));
            return UUID.randomUUID();
        });
        when(effects.showing(any())).thenReturn(true);
        when(plugin.getVfxService()).thenReturn(effects);
        sidebar = new Sidebar(plugin);
        when(plugin.getSidebar()).thenReturn(sidebar);
    }
    private static ItemStack item(String ref, int amount) {
        ItemStack item = mock(ItemStack.class, withSettings().stubOnly());
        when(item.getType()).thenReturn(ref.endsWith("_bow") ? Material.BOW : Material.STONE);
        when(item.getAmount()).thenReturn(amount);
        when(item.effectiveName()).thenReturn(Component.text(ref));
        return item;
    }
    public PlayerTalents talents(Hero hero) { return talents.computeIfAbsent(hero.id, id -> new PlayerTalents()); }
    public Hero of(Player player) { return heroes.stream().filter(h -> h.player == player).findFirst().orElseThrow(); }
    public Body of(Entity entity) { return things.stream().filter(b -> b.entity == entity).findFirst().orElseThrow(); }

    // ---- the server

    public Hero join(String name) { return join(name, UUID.randomUUID()); }
    /** The same id again is somebody who comes back. */
    public Hero join(String name, UUID id) {
        Hero hero = new Hero(name, crownWorld.data().spawn().in(world), id);
        heroes.add(hero);
        call(new PlayerJoinEvent(hero.player, Component.empty()));
        return hero;
    }
    public void quit(Hero hero) {
        call(new PlayerQuitEvent(hero.player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        hero.online = false;
    }
    public void tick(int times) {
        for (int i = 0; i < times; i++) {
            now++;
            for (Body body : List.copyOf(things)) body.step();
            for (Task task : List.copyOf(tasks)) if (!task.dead && task.due <= now) {
                if (task.period > 0) task.due = now + task.period; else task.dead = true;
                task.action.run();
            }
            tasks.removeIf(task -> task.dead);
        }
    }
    public int runningTasks() { return (int) tasks.stream().filter(task -> !task.dead).count(); }
    private void scheduler() {
        var scheduler = mock(BukkitScheduler.class, withSettings().stubOnly().defaultAnswer(call -> {
            if (!call.getMethod().getName().startsWith("runTask")) return RETURNS_DEFAULTS.answer(call);
            Object[] a = call.getArguments();
            Task task = new Task();
            task.action = (Runnable) a[1];
            task.due = now + Math.max(1, a.length > 2 ? ((Number) a[2]).longValue() : 1);
            task.period = a.length > 3 ? Math.max(1, ((Number) a[3]).longValue()) : 0;
            tasks.add(task);
            BukkitTask handle = mock(BukkitTask.class, withSettings().stubOnly());
            doAnswer(c -> { task.dead = true; return null; }).when(handle).cancel();
            when(handle.isCancelled()).thenAnswer(c -> task.dead);
            return handle;
        }));
        when(server.getScheduler()).thenReturn(scheduler);
    }
    private void events() {
        var manager = mock(PluginManager.class, withSettings().stubOnly());
        doAnswer(call -> { if (!listeners.contains(call.<Listener>getArgument(0))) listeners.add(call.getArgument(0)); return null; }).when(manager).registerEvents(any(), any());
        doAnswer(call -> { call(call.<Event>getArgument(0)); return null; }).when(manager).callEvent(any());
        when(server.getPluginManager()).thenReturn(manager);
    }
    private record Reaction(Listener listener, java.lang.reflect.Method method, EventHandler how) {}
    /** Hands an event to everybody who listens, in the order of their priorities. */
    public <T extends Event> T call(T event) {
        List<Reaction> found = new ArrayList<>();
        for (Listener listener : listeners) for (var method : listener.getClass().getMethods()) {
            EventHandler how = method.getAnnotation(EventHandler.class);
            if (how != null && method.getParameterCount() == 1 && method.getParameterTypes()[0].isInstance(event)) found.add(new Reaction(listener, method, how));
        }
        found.sort(Comparator.comparing(reaction -> reaction.how.priority().getSlot()));
        for (Reaction reaction : found) {
            if (reaction.how.ignoreCancelled() && event instanceof Cancellable cancellable && cancellable.isCancelled()) continue;
            try { reaction.method.setAccessible(true); reaction.method.invoke(reaction.listener, event); }
            catch (InvocationTargetException error) { throw new AssertionError(reaction.method.toString(), error.getCause()); }
            catch (IllegalAccessException error) { throw new AssertionError(error); }
        }
        return event;
    }
    private static Inventory chest(InventoryHolder holder, int size) {
        ItemStack[] content = new ItemStack[size];
        Inventory made = mock(Inventory.class, withSettings().stubOnly());
        when(made.getSize()).thenReturn(size);
        when(made.getHolder()).thenReturn(holder);
        when(made.getItem(anyInt())).thenAnswer(call -> content[call.<Integer>getArgument(0)]);
        doAnswer(call -> { content[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(made).setItem(anyInt(), any());
        return made;
    }

    // ---- scoreboards

    /** What one scoreboard shows at the right edge. */
    public static final class Board {
        private final Map<String, Integer> scores = new LinkedHashMap<>();
        private final Map<String, Component> names = new HashMap<>();
        public int changes;
        public boolean visible;
        /** From top to bottom. */
        public List<String> lines() {
            return scores.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .map(entry -> plain(names.getOrDefault(entry.getKey(), Component.text(entry.getKey())))).toList();
        }
    }
    public final Map<Scoreboard, Board> boards = new IdentityHashMap<>();
    public Board board(Hero hero) { return boards.get(hero.player.getScoreboard()); }
    private void boards() {
        var manager = mock(ScoreboardManager.class, withSettings().stubOnly());
        var main = board();
        when(manager.getMainScoreboard()).thenReturn(main);
        when(manager.getNewScoreboard()).thenAnswer(call -> board());
        when(server.getScoreboardManager()).thenReturn(manager);
    }
    private Scoreboard board() {
        Board state = new Board();
        var objective = mock(Objective.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "getScore" -> score(state, call.getArgument(0));
            case "setDisplaySlot" -> { state.visible = call.getArgument(0) != null; yield null; }
            default -> RETURNS_DEFAULTS.answer(call);
        }));
        var made = mock(Scoreboard.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "registerNewObjective", "getObjective" -> objective;
            case "resetScores" -> { state.scores.remove(String.valueOf((Object) call.getArgument(0))); state.names.remove(String.valueOf((Object) call.getArgument(0))); state.changes++; yield null; }
            case "getTeams" -> Set.of();
            default -> RETURNS_DEFAULTS.answer(call);
        }));
        boards.put(made, state);
        return made;
    }
    private static Score score(Board state, String entry) {
        return mock(Score.class, withSettings().stubOnly().defaultAnswer(call -> {
            boolean told = call.getArguments().length == 1;
            if (told) state.changes++;
            switch (call.getMethod().getName()) {
                case "setScore" -> state.scores.put(entry, call.getArgument(0));
                case "customName" -> { if (!told) return state.names.get(entry); state.names.put(entry, call.getArgument(0)); }
                default -> { return RETURNS_DEFAULTS.answer(call); }
            }
            return null;
        }));
    }

    // ---- the world

    private Object world(InvocationOnMock call) throws Throwable {
        Object[] a = call.getArguments();
        switch (call.getMethod().getName()) {
            case "getUID": return worldId; case "getName": return "crown_era"; case "getEnvironment": return World.Environment.NORMAL;
            case "isChunkLoaded", "isPositionLoaded": return true;
            case "getMinHeight": return -64; case "getMaxHeight": return 320; case "getTime", "getFullTime": return 6000L;
            case "getSpawnLocation": return crownWorld.data().spawn().in(world);
            case "getPlayers": return online();
            case "getNearbyPlayers": return online().stream().filter(p -> p.getLocation().distance((Location) a[0]) <= (double) a[1]).toList();
            case "getEntities": return things.stream().filter(b -> !b.removed).map(b -> b.entity).toList();
            case "getNearbyEntities": return List.of();
            case "spawn": {
                Body body = new Body((Class<?>) a[1], (Location) a[0], UUID.randomUUID());
                things.add(body);
                for (Object last : a) if (last instanceof Consumer<?> dress) consume(dress, body.entity);
                return body.entity;
            }
            case "getBlockAt": return a[0] instanceof Location l ? block(l.getBlockX(), l.getBlockY(), l.getBlockZ()) : block((int) a[0], (int) a[1], (int) a[2]);
            case "dropItem": return mock(Item.class);
            default: return RETURNS_DEFAULTS.answer(call);
        }
    }
    @SuppressWarnings("unchecked") private static <T> void consume(Consumer<?> consumer, T value) { ((Consumer<T>) consumer).accept(value); }
    private Block block(int x, int y, int z) {
        boolean full = y < floor;
        return mock(Block.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "isPassable", "isEmpty" -> !full; case "isSolid", "isCollidable" -> full; case "isLiquid" -> false;
            case "getBoundingBox" -> new org.bukkit.util.BoundingBox(x, y, z, x + 1, y + 1, z + 1);
            case "getType" -> full ? Material.STONE : Material.AIR;
            case "getX" -> x; case "getY" -> y; case "getZ" -> z; case "getWorld" -> world;
            case "getLocation" -> new Location(world, x, y, z);
            case "getRelative" -> call.getArgument(0) instanceof org.bukkit.block.BlockFace face ? block(x + face.getModX(), y + face.getModY(), z + face.getModZ())
                    : block(x + (int) call.getArgument(0), y + (int) call.getArgument(1), z + (int) call.getArgument(2));
            default -> RETURNS_DEFAULTS.answer(call);
        }));
    }
    public static String plain(Component component) { return PlainTextComponentSerializer.plainText().serialize(component); }
}
