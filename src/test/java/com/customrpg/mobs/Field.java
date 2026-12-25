package com.customrpg.mobs;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceCombatListener;
import com.customrpg.items.ItemRefs;
import com.customrpg.managers.*;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.party.PartyService;
import com.customrpg.players.PlayerStats;
import com.customrpg.rewards.KillCredit;
import com.customrpg.testing.TestItems;
import com.destroystokyo.paper.entity.Pathfinder;
import com.destroystokyo.paper.entity.ai.MobGoals;
import com.destroystokyo.paper.event.entity.*;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.*;
import org.bukkit.util.*;
import org.bukkit.util.Vector;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.util.*;
import java.util.function.Consumer;
import java.util.logging.*;

import static org.mockito.Mockito.*;

/**
 * A world without a server in which monsters are really spawned, looked after and slain. The ground is flat, one stands
 * at y=64. Blocks can be changed, creatures remember what they are told, tasks run with {@link #tick}, and events reach
 * every listener that was registered.
 */
public final class Field {
    public static final int FLOOR = 64;

    /** The state behind one mocked entity. */
    public final class Creature implements Answer<Object> {
        public final UUID id = UUID.randomUUID();
        public final Class<? extends Entity> type;
        public final Entity body;
        public final PersistentDataContainer data = TestItems.container();
        public final Map<Attribute, AttributeInstance> attributes = new HashMap<>();
        public final Map<EquipmentSlot, ItemStack> worn = new EnumMap<>(EquipmentSlot.class);
        public final Map<String, Object> memory = new HashMap<>();
        public final List<String> messages = new ArrayList<>();
        public final Set<BossBar> bars = new LinkedHashSet<>();
        public Location at, walkingTo;
        public double health = 20;
        public boolean removed, sees = true;
        Creature(Class<? extends Entity> type, Location at) {
            this.type = type;
            this.at = at.clone();
            body = mock(type, withSettings().stubOnly().defaultAnswer(this));
        }
        public Mob mob() { return (Mob) body; }
        public Player player() { return (Player) body; }
        public double base(Attribute attribute) { return attributes.get(attribute).getBaseValue(); }
        public String name() { return memory.get("customName") instanceof Component name ? plain(name) : ""; }
        private boolean dead() { return removed || body instanceof LivingEntity && health <= 0; }
        @Override public Object answer(InvocationOnMock call) throws Throwable {
            Object[] a = call.getArguments();
            String name = call.getMethod().getName();
            switch (name) {
                case "getLocation": return at.clone();
                case "getEyeLocation": return at.clone().add(0, 1.6, 0);
                case "getWorld": return at.getWorld();
                case "getServer": return server;
                case "getUniqueId": return id;
                case "getType": for (EntityType kind : EntityType.values()) if (kind.getEntityClass() == type) return kind; return EntityType.UNKNOWN;
                case "getName": return "P";
                case "name": return Component.text("P");
                case "isDead": return dead();
                case "isValid": case "isOnline": return !dead();
                case "getWidth": return .6;
                case "getHeight": return 1.95;
                case "getGameMode": return memory.getOrDefault("GameMode", GameMode.SURVIVAL);
                case "hasPermission": return true;
                case "hasLineOfSight": return sees;
                case "teleport": at = ((Location) a[0]).clone(); return true;
                case "getHealth": return health;
                case "getMaxHealth": return attribute(Attribute.MAX_HEALTH).getBaseValue();
                case "setHealth": health = (double) a[0]; return null;
                case "getPersistentDataContainer": return data;
                case "getAttribute": return attribute((Attribute) a[0]);
                case "getEquipment": return mock(EntityEquipment.class, withSettings().stubOnly().defaultAnswer(gear -> {
                    switch (gear.getMethod().getName()) {
                        case "clear" -> worn.clear();
                        case "setItem" -> worn.put(gear.getArgument(0), gear.getArgument(1));
                        case "setDropChance" -> memory.put("drop " + gear.getArgument(0), gear.getArgument(1));
                        default -> {}
                    }
                    return RETURNS_DEFAULTS.answer(gear);
                }));
                case "getPathfinder": return mock(Pathfinder.class, withSettings().stubOnly().defaultAnswer(path -> {
                    if (path.getMethod().getName().equals("moveTo")) walkingTo = path.getArgument(0) instanceof Entity goal ? goal.getLocation() : path.getArgument(0);
                    return path.getMethod().getReturnType() == boolean.class ? (Object) true : RETURNS_DEFAULTS.answer(path);
                }));
                case "setTarget": {
                    if (a[0] != null) {
                        var event = new EntityTargetLivingEntityEvent(body, (LivingEntity) a[0], EntityTargetEvent.TargetReason.CUSTOM);
                        call(event);
                        if (event.isCancelled()) return null;
                    }
                    memory.put("Target", a[0]);
                    return null;
                }
                case "getTarget": return memory.get("Target") instanceof LivingEntity prey && !prey.isDead() ? prey : null;
                case "remove": leave(this, EntityRemoveEvent.Cause.PLUGIN); return null;
                case "sendMessage": messages.add(a[0] instanceof Component line ? plain(line) : String.valueOf(a[0])); return null;
                case "showBossBar": bars.add((BossBar) a[0]); return null;
                case "hideBossBar": bars.remove((BossBar) a[0]); return null;
                default: break;
            }
            if (a.length == 1 && call.getMethod().getReturnType() == void.class) { memory.put(name.startsWith("set") ? name.substring(3) : name, a[0]); return null; }
            String asked = name.startsWith("get") ? name.substring(3) : name.startsWith("is") ? name.substring(2) : name;
            if (a.length == 0 && memory.containsKey(asked)) return memory.get(asked);
            return RETURNS_DEFAULTS.answer(call);
        }
        private AttributeInstance attribute(Attribute wanted) {
            return attributes.computeIfAbsent(wanted, key -> {
                double[] base = {key == Attribute.MAX_HEALTH ? 20 : key == Attribute.MOVEMENT_SPEED ? .2 : 1};
                return mock(AttributeInstance.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
                    case "getBaseValue", "getValue" -> base[0];
                    case "setBaseValue" -> { base[0] = call.getArgument(0); yield null; }
                    case "getModifiers" -> List.of();
                    default -> RETURNS_DEFAULTS.answer(call);
                }));
            });
        }
    }
    private static final class Task {
        final Runnable run;
        final long period;
        long next;
        boolean over;
        Task(Runnable run, long next, long period) { this.run = run; this.next = next; this.period = period; }
    }
    private record Handler(Listener owner, java.lang.reflect.Method method, EventHandler rule) {}

    public final CustomRPG plugin = mock(CustomRPG.class);
    public final Server server = mock(Server.class);
    public final World world = mock(World.class, withSettings().stubOnly().defaultAnswer(this::world));
    public final WorldZoneManager zones = mock(WorldZoneManager.class);
    public final ProtectionAreaManager protection = mock(ProtectionAreaManager.class);
    public final MonsterCombat combat = mock(MonsterCombat.class);
    public final PlayerStatsManager stats = mock(PlayerStatsManager.class);
    public final ItemRefs items = mock(ItemRefs.class);
    public final List<Creature> creatures = new ArrayList<>();
    public final Map<Vector, Material> blocks = new HashMap<>();
    private final Map<Vector, Block> known = new HashMap<>();
    public World.Environment environment = World.Environment.NORMAL;
    public boolean day;
    /** Chunks "x z" that are not loaded. */
    public final Set<String> unloaded = new HashSet<>();
    public final List<String> sounds = new ArrayList<>(), log = new ArrayList<>(), given = new ArrayList<>();
    public final Map<UUID, Long> experience = new HashMap<>();
    public final Map<UUID, Integer> levels = new HashMap<>();
    public final List<Creature> lying = new ArrayList<>();
    public MobKinds kinds = TestKinds.bundled();
    public final MobBrains brains = mock(MobBrains.class);
    public final MobManager mobs;
    public final Herd herd;
    public final KillCredit credit;
    public final PartyService parties;
    private final List<Task> tasks = new ArrayList<>();
    private final List<Handler> handlers = new ArrayList<>();
    public long now;

    public Field() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new java.util.logging.Handler() {
            @Override public void publish(LogRecord record) { log.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        when(plugin.getLogger()).thenReturn(logger);
        when(plugin.getTalentRuntimes()).thenReturn(mock(com.customrpg.talents.runtime.TalentRuntimes.class));
        when(plugin.getServer()).thenReturn(server);
        when(server.getWorlds()).thenReturn(List.of(world));
        when(server.getWorld("field")).thenReturn(world);
        when(server.getMobGoals()).thenReturn(mock(MobGoals.class));
        when(server.getCurrentTick()).thenAnswer(call -> (int) now);
        when(server.getPlayer(any(UUID.class))).thenAnswer(call -> creatures.stream().filter(c -> c.id.equals(call.getArgument(0)) && c.body instanceof Player).map(c -> c.body).findFirst().orElse(null));
        when(server.getOnlinePlayers()).thenAnswer(call -> players());
        PluginManager manager = mock(PluginManager.class);
        when(server.getPluginManager()).thenReturn(manager);
        doAnswer(call -> { call((Event) call.getArgument(0)); return null; }).when(manager).callEvent(any());
        doAnswer(call -> { listen(call.getArgument(0)); return null; }).when(manager).registerEvents(any(), any());
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTaskTimer(any(), any(Runnable.class), anyLong(), anyLong())).thenAnswer(call -> task(call.getArgument(1), call.getArgument(2), call.getArgument(3)));
        when(scheduler.runTaskLater(any(), any(Runnable.class), anyLong())).thenAnswer(call -> task(call.getArgument(1), call.getArgument(2), 0));

        when(plugin.getWorldZoneManager()).thenReturn(zones);
        when(plugin.getProtectionAreaManager()).thenReturn(protection);
        when(plugin.getMonsterCombat()).thenReturn(combat);
        when(combat.fair(any())).thenAnswer(call -> !call.<Player>getArgument(0).isDead() && call.<Player>getArgument(0).getGameMode() == GameMode.SURVIVAL);
        when(combat.target(any(), anyDouble())).thenAnswer(call -> {
            Location from = call.<LivingEntity>getArgument(0).getLocation();
            return players().stream().filter(p -> combat.fair(p) && p.getLocation().distance(from) <= call.<Double>getArgument(1)).min(Comparator.comparingDouble(p -> p.getLocation().distance(from))).orElse(null);
        });
        when(plugin.getPlayerStatsManager()).thenReturn(stats);
        when(stats.getStats(any(Player.class))).thenAnswer(call -> {
            int level = levels.getOrDefault(call.<Player>getArgument(0).getUniqueId(), 1);
            PlayerStats own = mock(PlayerStats.class);
            when(own.getLevel()).thenReturn(level);
            return own;
        });
        doAnswer(call -> experience.merge(call.<Player>getArgument(0).getUniqueId(), call.getArgument(1), Long::sum)).when(stats).addExp(any(), anyLong());
        when(plugin.getItemRefs()).thenReturn(items);
        when(items.create(anyString(), anyInt())).thenAnswer(call -> {
            String ref = call.getArgument(0);
            if (ref.startsWith("unknown:")) return null;
            ItemStack item = TestItems.of(Material.PAPER, call.getArgument(1));
            return mock(ItemStack.class, withSettings().stubOnly().defaultAnswer(ask -> ask.getMethod().getName().equals("effectiveName") ? Component.text(ref) : ask.getMethod().invoke(item, ask.getArguments())));
        });
        when(items.give(any(), anyString(), anyInt())).thenAnswer(call -> given.add(call.getArgument(1) + " ×" + call.getArgument(2)));
        BalanceCombatListener balance = mock(BalanceCombatListener.class);
        when(plugin.getBalanceCombatListener()).thenReturn(balance);
        when(balance.hit(any())).thenReturn(10.0);
        when(balance.level(any())).thenReturn(1);

        mobs = new MobManager(plugin, () -> kinds);
        when(plugin.getMobManager()).thenReturn(mobs);
        MobLeashManager leash = new MobLeashManager(plugin);
        when(plugin.getMobLeashManager()).thenReturn(leash);
        parties = new PartyService(plugin);
        when(plugin.getParties()).thenReturn(parties);
        credit = new KillCredit(plugin);
        when(plugin.getKillCredit()).thenReturn(credit);
        listen(credit);
        herd = new Herd(plugin, mobs, brains);
        when(plugin.getHerd()).thenReturn(herd);
        listen(herd);
        herd.start();
    }

    // ---- people and creatures

    public static String plain(Component text) { return PlainTextComponentSerializer.plainText().serialize(text); }
    public Location at(double x, double z) { return at(x, FLOOR, z); }
    public Location at(double x, double y, double z) { return new Location(world, x, y, z); }
    public Creature join(double x, double z) { return enter(new Creature(Player.class, at(x, z))); }
    public List<Player> players() { return creatures.stream().filter(c -> !c.removed && c.body instanceof Player).map(Creature::player).toList(); }
    public List<Creature> monsters() { return creatures.stream().filter(c -> !c.dead() && mobs.getCustomMobKey(c.body) != null).toList(); }
    public List<Creature> all(Class<? extends Entity> type) { return creatures.stream().filter(c -> !c.removed && type.isInstance(c.body)).toList(); }
    public Creature of(Entity entity) { return creatures.stream().filter(c -> c.body == entity).findFirst().orElseThrow(); }
    public Creature spawn(String id, double x, double z, int level) { return of(Objects.requireNonNull(mobs.spawnCustomMobWithLevelExact(id, at(x, z), level), id)); }
    /** A creature of vanilla. */
    public Creature wild(Class<? extends Entity> type, double x, double z) { return enter(new Creature(type, at(x, z))); }
    private Creature enter(Creature made) {
        creatures.add(made);
        call(new EntityAddToWorldEvent(made.body, world));
        return made;
    }
    private void leave(Creature creature, EntityRemoveEvent.Cause cause) {
        if (creature.removed) return;
        creature.removed = true;
        call(new EntityRemoveFromWorldEvent(creature.body, world));
        call(new EntityRemoveEvent(creature.body, cause));
    }
    /** Its chunk is unloaded: gone without dying. */
    public void unload(Creature creature) { leave(creature, EntityRemoveEvent.Cause.UNLOAD); }
    /** A hit that went through every listener. */
    public EntityDamageByEntityEvent hit(Entity source, Creature target, double amount) {
        var event = mock(EntityDamageByEntityEvent.class);
        boolean[] cancelled = {false};
        when(event.getDamager()).thenReturn(source);
        when(event.getEntity()).thenReturn(target.body);
        when(event.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        when(event.getDamage()).thenReturn(amount);
        when(event.getFinalDamage()).thenReturn(amount);
        when(event.isCancelled()).thenAnswer(call -> cancelled[0]);
        doAnswer(call -> cancelled[0] = call.getArgument(0)).when(event).setCancelled(anyBoolean());
        call(event);
        if (!cancelled[0]) target.health = Math.max(0, target.health - amount);
        return event;
    }
    public EntityDeathEvent kill(Creature target, Player killer) {
        target.health = 0;
        target.memory.put("Killer", killer);
        var event = new EntityDeathEvent((LivingEntity) target.body, mock(org.bukkit.damage.DamageSource.class), new ArrayList<>(List.of(TestItems.of(Material.ROTTEN_FLESH, 1))), 5);
        call(event);
        leave(target, EntityRemoveEvent.Cause.DEATH);
        return event;
    }

    // ---- time and events

    public void tick(int times) {
        for (int i = 0; i < times; i++) {
            now++;
            for (Task task : List.copyOf(tasks)) if (!task.over && task.next <= now) {
                task.run.run();
                if (task.period > 0) task.next = now + task.period; else task.over = true;
            }
            tasks.removeIf(task -> task.over);
        }
    }
    private BukkitTask task(Runnable run, long delay, long period) {
        Task made = new Task(run, now + Math.max(1, delay), period);
        tasks.add(made);
        BukkitTask handle = mock(BukkitTask.class);
        doAnswer(call -> made.over = true).when(handle).cancel();
        return handle;
    }
    public void listen(Listener listener) {
        for (var method : listener.getClass().getMethods()) {
            var rule = method.getAnnotation(EventHandler.class);
            if (rule == null) continue;
            method.setAccessible(true);
            handlers.add(new Handler(listener, method, rule));
        }
        handlers.sort(Comparator.comparing(handler -> handler.rule.priority()));
    }
    public void call(Event event) {
        for (Handler handler : List.copyOf(handlers)) {
            if (!handler.method.getParameterTypes()[0].isInstance(event) || handler.rule.ignoreCancelled() && event instanceof Cancellable maybe && maybe.isCancelled()) continue;
            try { handler.method.invoke(handler.owner, event); }
            catch (ReflectiveOperationException failed) { throw new AssertionError(handler.method + " failed", failed.getCause()); }
        }
    }

    // ---- the ground

    public void set(int x, int y, int z, Material type) { blocks.put(new Vector(x, y, z), type); }
    private Material type(int x, int y, int z) { return blocks.getOrDefault(new Vector(x, y, z), y < FLOOR ? Material.STONE : Material.AIR); }
    /** Height of what is in the way inside a block, 0 when one can walk through. */
    private static double height(Material type) {
        return switch (type) {
            case AIR, LIGHT, SHORT_GRASS, WATER, LAVA, SEAGRASS, BUBBLE_COLUMN, TORCH -> 0;
            case WHITE_CARPET -> 1 / 16.0;
            case STONE_SLAB -> .5;
            case OAK_FENCE -> 1.5;
            default -> 1;
        };
    }
    private Block block(int x, int y, int z) { return known.computeIfAbsent(new Vector(x, y, z), at -> mock(Block.class, withSettings().stubOnly().defaultAnswer(call -> ask(call, x, y, z)))); }
    private Object ask(InvocationOnMock call, int x, int y, int z) throws Throwable {
        Material type = type(x, y, z);
        double height = height(type);
        return switch (call.getMethod().getName()) {
            case "getType" -> type;
            case "isPassable" -> height == 0;
            case "isSolid" -> height > 0;
            case "isLiquid" -> type == Material.WATER || type == Material.LAVA;
            case "getBoundingBox" -> new BoundingBox(x, y, z, x + 1, y + Math.min(1, height), z + 1);
            case "getX" -> x; case "getY" -> y; case "getZ" -> z;
            case "getWorld" -> world;
            case "getLocation" -> at(x, y, z);
            case "getRelative" -> { BlockFace face = call.getArgument(0); yield block(x + face.getModX(), y + face.getModY(), z + face.getModZ()); }
            default -> RETURNS_DEFAULTS.answer(call);
        };
    }
    private boolean collides(BoundingBox box) {
        for (int x = (int) Math.floor(box.getMinX()); x < box.getMaxX(); x++) for (int y = (int) Math.floor(box.getMinY()); y < box.getMaxY(); y++) for (int z = (int) Math.floor(box.getMinZ()); z < box.getMaxZ(); z++) {
            double height = height(type(x, y, z));
            if (height > 0 && y + height > box.getMinY() + 1e-6) return true;
        }
        return false;
    }
    @SuppressWarnings("unchecked")
    private Object world(InvocationOnMock call) throws Throwable {
        Object[] a = call.getArguments();
        switch (call.getMethod().getName()) {
            case "getName": return "field";
            case "getUID": return new UUID(0, 1);
            case "isChunkLoaded": return !unloaded.contains(a[0] + " " + a[1]);
            case "getMinHeight": return -64;
            case "getMaxHeight": return 320;
            case "getWorldBorder": return mock(WorldBorder.class, withSettings().stubOnly().defaultAnswer(border -> border.getMethod().getName().equals("isInside") ? true : RETURNS_DEFAULTS.answer(border)));
            case "getBlockAt": return a[0] instanceof Location at ? block(at.getBlockX(), at.getBlockY(), at.getBlockZ()) : block((int) a[0], (int) a[1], (int) a[2]);
            case "hasCollisionsIn": return collides((BoundingBox) a[0]);
            case "getPlayers": return players();
            case "getEnvironment": return environment;
            case "isDayTime": return day;
            case "getHighestBlockYAt": {
                Location at = (Location) a[0];
                for (int y = 130; ; y--) if (type(at.getBlockX(), y, at.getBlockZ()) != Material.AIR) return y;
            }
            case "getNearbyPlayers": return players().stream().filter(p -> p.getLocation().distance((Location) a[0]) <= (double) a[1]).toList();
            case "getEntitiesByClass": return creatures.stream().filter(c -> !c.removed && ((Class<?>) a[0]).isInstance(c.body)).map(c -> c.body).toList();
            case "playSound": sounds.add(String.valueOf(a[1])); return null;
            case "dropItemNaturally": {
                Creature item = new Creature(Item.class, (Location) a[0]);
                item.memory.put("ItemStack", a[1]);
                ((Consumer<Entity>) a[2]).accept(item.body);
                lying.add(item);
                return item.body;
            }
            case "spawn": {
                Creature made = new Creature((Class<? extends Entity>) a[1], (Location) a[0]);
                ((Consumer<Entity>) a[a.length - 1]).accept(made.body);
                return enter(made).body;
            }
            default: return RETURNS_DEFAULTS.answer(call);
        }
    }
}
