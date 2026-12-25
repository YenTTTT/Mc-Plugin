package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import com.customrpg.managers.*;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.players.*;
import com.customrpg.talents.*;
import com.customrpg.talents.series.AllSeries;
import com.customrpg.testing.TestItems;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.*;
import org.bukkit.util.Vector;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

import static org.mockito.Mockito.*;

/**
 * A flat world without a server in which talent skills really run: bodies move, projectiles fly, walls block,
 * and every effect goes through the real visual runtime. The floor is at y=64. The hero stands at 0,0 and looks
 * along +z, so +x is to the hero's left. The hero's reference DPS is 100, so a hit of 50 is worth k=0.5.
 */
public final class Arena {
    public static final double FLOOR = 64, DPS = 100;
    /** One ordinary hit of a monster. The hero has 100 health, so six of them are nearly deadly. */
    public static final double HIT = 16;
    public record Hit(long tick, double k, DamagePool pool, String skill) {}

    /** The state behind one mocked creature. */
    public final class Fighter implements Answer<Object> {
        public final UUID id = nextId();
        public final List<Hit> hits = new ArrayList<>();
        public final Map<String, Object> memory = new HashMap<>();
        public double maxHealth = 1_000_000, health = maxHealth, absorption, width = .6, height = 1.8;
        public Location at; public Vector velocity = new Vector();
        /** A dummy stays where it is unless something throws it. */
        public Vector walk = new Vector();
        public boolean removed;
        /** Belongs to the tier of bosses: hardly pushed, never stunned for long. */
        public boolean boss; public double healed; public int rgb = 0x9A5B4F;
        final Class<? extends LivingEntity> type; final EntityType kind;
        private final org.bukkit.persistence.PersistentDataContainer data = TestItems.container();
        private final org.bukkit.inventory.EntityEquipment equipment = mock(org.bukkit.inventory.EntityEquipment.class, withSettings().stubOnly());
        private final Map<String, org.bukkit.attribute.AttributeInstance> attributes = new HashMap<>();
        private int frames, fire; private boolean aware = true, gravity = true;
        /** Until when each potion effect lasts. */
        public final Map<org.bukkit.potion.PotionEffectType, Long> potions = new HashMap<>();
        public long potion(org.bukkit.potion.PotionEffectType type) { return Math.max(0, potions.getOrDefault(type, 0L) - now); }
        public final LivingEntity body;

        private Fighter(Class<? extends LivingEntity> type, EntityType kind, Location at) {
            this.type = type; this.kind = kind; this.at = at;
            body = mock(type, withSettings().stubOnly().defaultAnswer(this));
        }
        public Fighter health(double amount) { maxHealth = health = amount; return this; }
        public Fighter walking(double x, double z) { walk = new Vector(x, 0, z); return this; }
        public boolean dead() { return removed || health <= 0; }
        /** Everything this fighter took, in seconds of reference DPS. */
        public double taken() { return hits.stream().mapToDouble(Hit::k).sum(); }
        public double taken(DamagePool pool) { return hits.stream().filter(h -> h.pool == pool).mapToDouble(Hit::k).sum(); }
        private void damage(double amount, Entity source) {
            if (dead() || source == null && amount <= 0) return;
            double soaked = Math.min(absorption, amount);
            absorption -= soaked; health = Math.max(0, health - (amount - soaked));
            boolean monster = source != null && !(source instanceof Player) && body instanceof Player;
            hits.add(new Hit(now, amount / (monster ? HIT : DPS), SkillDamageGuard.pool(source), skill));
            if (health <= 0) die(source instanceof Player player ? player : null);
        }
        private void die(Player killer) {
            memory.put("killer", killer);
            EntityDeathEvent event = mock(EntityDeathEvent.class);
            when(event.getEntity()).thenReturn(body);
            hub.onDeath(event);
            if (!(body instanceof Player)) hub.summons().onDeath(event);
        }
        /** How large the body is now: everything about it grows with the attribute, as in the game. */
        private double grown() { var scale = attributes.get("minecraft:scale"); return scale == null ? 1 : scale.getValue(); }
        private Location eye() { return at.clone().add(0, height * grown() * .9, 0); }
        @Override public Object answer(InvocationOnMock call) throws Throwable {
            Object[] a = call.getArguments();
            String name = call.getMethod().getName();
            switch (name) {
                case "getLocation": if (a.length == 1) { Location out = (Location) a[0]; out.setWorld(world); out.set(at.getX(), at.getY(), at.getZ()); out.setYaw(at.getYaw()); out.setPitch(at.getPitch()); return out; } return at.clone();
                case "getEyeLocation": return eye();
                case "getEyeHeight": return height * grown() * .9;
                case "getX": return at.getX(); case "getY": return at.getY(); case "getZ": return at.getZ();
                case "getYaw": return at.getYaw(); case "getPitch": return at.getPitch(); case "getBodyYaw": return at.getYaw();
                case "getWorld": return world; case "getServer": return server; case "getUniqueId": return id; case "getEntityId": return id.hashCode();
                case "getType": return kind; case "getName": return body instanceof Player ? "P" + id.toString().substring(0, 6) : kind.name();
                case "isDead": return dead(); case "isValid": return !dead(); case "isOnline", "isConnected": return !removed; case "isOnGround": return at.getY() <= FLOOR + .03;
                case "isSneaking": return Boolean.TRUE.equals(memory.get("sneaking"));
                case "getGameMode": return GameMode.SURVIVAL; case "isInvulnerable": return false; case "getHeight": return height * grown(); case "getWidth": return width * grown();
                case "getBoundingBox": return box();
                case "getVelocity": return velocity.clone();
                case "setVelocity": velocity = ((Vector) a[0]).clone(); return null;
                case "teleport", "teleportAsync": { Location to = a[0] instanceof Location l ? l : ((Entity) a[0]).getLocation(); at = to.clone(); at.setWorld(world); velocity = new Vector(); return name.equals("teleport") ? true : java.util.concurrent.CompletableFuture.completedFuture(true); }
                case "collidesAt": { Location to = (Location) a[0]; return blocked(BoundingBox.of(to.toVector().add(new Vector(0, height / 2, 0)), width / 2 - .01, height / 2 - .02, width / 2 - .01)); }
                case "getHealth": return health; case "getMaxHealth": return maxHealth;
                case "setHealth": { double next = (double) a[0]; if (next > health) healed += next - health; health = next; return null; }
                case "heal": { double before = health; health = Math.min(maxHealth, health + (double) a[0]); healed += health - before; return null; }
                case "getAbsorptionAmount": return absorption; case "setAbsorptionAmount": absorption = (double) a[0]; return null;
                case "damage": damage((double) a[0], a.length > 1 && a[1] instanceof Entity source ? source : null); return null;
                case "getNoDamageTicks": return frames; case "setNoDamageTicks": frames = (int) a[0]; return null;
                case "getFireTicks": return fire; case "setFireTicks": fire = (int) a[0]; return null;
                case "getPersistentDataContainer": return data; case "getEquipment": return equipment;
                case "getAttribute": return attributes.computeIfAbsent(String.valueOf(((Keyed) a[0]).getKey()), key -> attribute(key.endsWith("max_health") ? maxHealth : key.endsWith("knockback_resistance") ? 0 : key.endsWith("scale") ? 1 : .25));
                case "getPathfinder": return pathfinder();
                case "isAware": return aware; case "setAware": aware = (boolean) a[0]; return null;
                case "hasGravity": return gravity; case "setGravity": gravity = (boolean) a[0]; return null;
                case "remove": removed = true; return null;
                case "addPotionEffect": { var effect = (org.bukkit.potion.PotionEffect) a[0]; potions.merge(effect.getType(), now + effect.getDuration(), Math::max); return true; }
                case "removePotionEffect": potions.remove(a[0]); return null;
                case "hasPotionEffect": return potion((org.bukkit.potion.PotionEffectType) a[0]) > 0;
                case "getKiller": return memory.get("killer");
                case "getNearbyEntities": { BoundingBox area = box().expand((double) a[0], (double) a[1], (double) a[2]); List<Entity> near = new ArrayList<>(); for (Fighter f : fighters) if (f != this && !f.removed && f.box().overlaps(area)) near.add(f.body); return near; }
                case "hasLineOfSight": return true; case "canSee": return true;
                case "sendMessage", "sendActionBar": if (a.length > 0 && body instanceof Player) messages.add(String.valueOf(a[0])); return null;
                case "lookAt": return null;
                case "setPlayerTime": memory.put("PlayerTimeOffset", a[0]); memory.put("PlayerTimeRelative", a[1]); return null;
                case "spigot": return respawning();
                case "isTamed": return false;
                default: break;
            }
            // Anything a body is told is remembered, so a later question gets the same answer.
            if (name.startsWith("set") && a.length == 1) { memory.put(name.substring(3), a[0]); return RETURNS_DEFAULTS.answer(call); }
            if (a.length == 0 && (name.startsWith("get") || name.startsWith("is")) && memory.containsKey(name.substring(name.startsWith("is") ? 2 : 3))) return memory.get(name.substring(name.startsWith("is") ? 2 : 3));
            return RETURNS_DEFAULTS.answer(call);
        }
        /** Leaves the death screen: back at a waystone far away, unless somebody has another place in mind. */
        private Player.Spigot respawning() {
            return mock(Player.Spigot.class, withSettings().stubOnly().defaultAnswer(call -> {
                if (!call.getMethod().getName().equals("respawn") || health > 0) return RETURNS_DEFAULTS.answer(call);
                var event = mock(org.bukkit.event.player.PlayerRespawnEvent.class);
                when(event.getPlayer()).thenReturn((Player) body);
                at = new Location(world, 200, FLOOR, 200); velocity = new Vector(); health = maxHealth;
                doAnswer(place -> { at = place.<Location>getArgument(0).clone(); return null; }).when(event).setRespawnLocation(any(Location.class));
                hub.fallen().onRespawn(event);
                return null;
            }));
        }
        private com.destroystokyo.paper.entity.Pathfinder pathfinder() {
            return mock(com.destroystokyo.paper.entity.Pathfinder.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
                case "moveTo" -> {
                    Object goal = call.getArgument(0);
                    Vector to = (goal instanceof Entity e ? e.getLocation() : goal instanceof Location l ? l : at).toVector().subtract(at.toVector()).setY(0);
                    double speed = .22 * (call.getArguments().length > 1 && call.getArgument(1) instanceof Double d ? d : 1);
                    walk = to.lengthSquared() < .01 ? new Vector() : to.normalize().multiply(speed);
                    yield true;
                }
                case "stopPathfinding" -> { walk = new Vector(); yield null; }
                default -> RETURNS_DEFAULTS.answer(call);
            }));
        }
        public BoundingBox box() { double tall = height * grown(), wide = width * grown(); return BoundingBox.of(at.toVector().add(new Vector(0, tall / 2, 0)), wide / 2, tall / 2, wide / 2); }
        private void move() {
            if (dead()) return;
            boolean held = !(body instanceof Player) && (hub.controls().held(body) || !aware);
            Vector step = velocity.clone();
            if (!held) step.add(walk.clone().multiply(1 - hub.controls().slowed(body)));
            for (double[] axis : new double[][]{{step.getX(), 0}, {0, step.getZ()}}) {
                BoundingBox next = box().shift(axis[0], .05, axis[1]);
                if (!blocked(next)) at.add(axis[0], 0, axis[1]);
            }
            at.setY(Math.max(FLOOR, at.getY() + step.getY()));
            boolean ground = at.getY() <= FLOOR + 1e-6;
            velocity.multiply(ground ? .55 : .91);
            if (gravity && !ground && !Boolean.TRUE.equals(memory.get("Flying"))) velocity.setY(velocity.getY() - .08); else if (ground && velocity.getY() < 0) velocity.setY(0);
        }
        private boolean shown() { return !dead(); }
    }
    private static org.bukkit.attribute.AttributeInstance attribute(double start) {
        double[] base = {start};
        Map<Key, org.bukkit.attribute.AttributeModifier> modifiers = new LinkedHashMap<>();
        return mock(org.bukkit.attribute.AttributeInstance.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "getBaseValue", "getDefaultValue" -> base[0];
            case "setBaseValue" -> { base[0] = call.getArgument(0); yield null; }
            case "getValue" -> {
                double value = base[0];
                for (var m : modifiers.values()) if (m.getOperation() == org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) value += m.getAmount();
                for (var m : modifiers.values()) if (m.getOperation() != org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) value *= 1 + m.getAmount();
                yield value;
            }
            case "addModifier", "addTransientModifier" -> { org.bukkit.attribute.AttributeModifier m = call.getArgument(0); modifiers.put(new Key(m.getKey().toString()), m); yield null; }
            case "removeModifier" -> { Object m = call.getArgument(0); modifiers.remove(new Key(m instanceof org.bukkit.attribute.AttributeModifier own ? own.getKey().toString() : String.valueOf(m))); yield null; }
            case "getModifiers" -> List.copyOf(modifiers.values());
            case "getModifier" -> modifiers.get(new Key(String.valueOf((Object) call.getArgument(0))));
            default -> RETURNS_DEFAULTS.answer(call);
        }));
    }
    private record Key(String id) {}

    public final CustomRPG plugin = mock(CustomRPG.class, withSettings().stubOnly());
    public final Server server = mock(Server.class, withSettings().stubOnly());
    public final World world;
    public final CombatBalance balance = mock(CombatBalance.class, withSettings().stubOnly());
    public final TalentManager talents = mock(TalentManager.class, withSettings().stubOnly());
    public final List<Fighter> fighters = new ArrayList<>();
    public final List<BoundingBox> walls = new ArrayList<>();
    public final List<String> messages = new ArrayList<>();
    public final List<String> ignited = new ArrayList<>();
    public final VfxSheet.Recorder recorder = new VfxSheet.Recorder();
    public final VfxRuntime vfx = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
    /** One entry per tick: what a client would have seen. */
    public final List<VfxSheet.Frame> frames = new ArrayList<>();
    public final TalentRuntimes hub;
    /** Monsters fight in the same arena by their own rules. */
    public final MonsterCombat combat;
    public final TalentTree tree;
    public final Fighter hero;
    public final Player player;
    /** Effects that found no room on stage, and the worst numbers seen. */
    public int refused, worstModels, rejectedModels, rejectedSamples;
    public boolean keepFrames;
    /** How much of the sky every block sees: 15 under the open sky, 0 in a cave. */
    public int skyLight;
    public final List<org.bukkit.inventory.ItemStack> drops = new ArrayList<>();
    private final Map<UUID, PlayerTalents> learned = new HashMap<>();
    private final Map<TalentBranch, TalentTree> trees = new EnumMap<>(TalentBranch.class);
    /**
     * How many arenas each test has opened. Where a splash lands hangs on the ids, so a test gets the same ones every time: it passes always or never.
     * -Darena.luck=2 gives all of them another chance.
     */
    private static final Map<String, Integer> OPENED = new java.util.concurrent.ConcurrentHashMap<>();
    private final long place = place();
    private int ids;
    private final UUID worldId = nextId();
    private String skill = "";
    private long now, effects;

    private static long place() {
        String test = StackWalker.getInstance().walk(calls -> calls.filter(call -> call.getClassName().endsWith("Test")).map(call -> call.getClassName() + "#" + call.getMethodName()).findFirst()).orElse("no test");
        long hash = 1125899906842597L;
        for (char letter : (test + "#" + OPENED.merge(test, 1, Integer::sum) + System.getProperty("arena.luck", "")).toCharArray()) hash = 31 * hash + letter;
        return hash;
    }
    private UUID nextId() { return new UUID(place, (place ^ ++ids) * 0x9E3779B97F4A7C15L); }

    /** A hero who has learned every talent of one branch to its highest rank. */
    public static Arena of(TalentBranch branch) { return new Arena(branch, 99); }
    public static Arena of(TalentBranch branch, int rank) { return new Arena(branch, rank); }
    /** The bundled talent file of a branch. */
    public static TalentTree bundled(TalentBranch branch) {
        String path = "config/talents/" + branch.name().toLowerCase(Locale.ROOT) + ".yml";
        try (InputStream in = Arena.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("No file " + path);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return TalentCatalog.parse(branch, yaml);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException error) { throw new IllegalStateException(path + ": " + error.getMessage(), error); }
    }

    private Arena(TalentBranch branch, int rank) {
        tree = bundled(branch); trees.put(branch, tree);
        world = mock(World.class, withSettings().stubOnly().defaultAnswer(this::world));
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getLogger("arena"));
        when(plugin.getCombatBalance()).thenReturn(balance);
        when(plugin.getTalentManager()).thenReturn(talents);
        PluginManager events = mock(PluginManager.class, withSettings().stubOnly());
        when(server.getPluginManager()).thenReturn(events);
        when(server.getWorlds()).thenReturn(List.of(world));
        when(server.getPlayer(any(UUID.class))).thenAnswer(call -> fighters.stream().filter(f -> f.id.equals(call.getArgument(0)) && f.body instanceof Player).map(f -> f.body).findFirst().orElse(null));
        when(balance.skillDps(any())).thenReturn(DPS);
        when(balance.heal(any(), anyDouble())).thenAnswer(call -> {
            Fighter f = of(call.<Entity>getArgument(0)); double before = f.health, amount = call.getArgument(1);
            f.health = Math.min(f.maxHealth, f.health + amount); f.healed += amount; return f.health - before;
        });
        doAnswer(call -> { ignited.add(now + " " + call.getArgument(2)); return null; }).when(balance).ignite(any(), any(), anyInt());
        PlayerStats stats = mock(PlayerStats.class, withSettings().stubOnly());
        when(stats.getLevel()).thenReturn(30); when(stats.getTotalSpirit()).thenReturn(0);
        PlayerStatsManager statsManager = mock(PlayerStatsManager.class, withSettings().stubOnly());
        when(statsManager.getStats(any(Player.class))).thenReturn(stats);
        when(plugin.getPlayerStatsManager()).thenReturn(statsManager);
        // Whoever has the flag is a boss of the story to everybody who asks.
        var kind = mock(com.customrpg.mobs.MobKind.class, withSettings().stubOnly()); when(kind.tier()).thenReturn(com.customrpg.mobs.MobKind.Tier.BOSS);
        var mobs = mock(com.customrpg.managers.MobManager.class, withSettings().stubOnly()); when(mobs.getMobData("boss")).thenReturn(kind);
        when(mobs.getCustomMobKey(any())).thenAnswer(call -> fighters.stream().anyMatch(f -> f.boss && f.body == call.getArgument(0)) ? "boss" : null);
        when(plugin.getMobManager()).thenReturn(mobs);
        when(statsManager.files()).thenReturn(new com.customrpg.players.PlayerFiles(java.util.logging.Logger.getAnonymousLogger()));
        when(talents.getPlayerTalents(any(Player.class))).thenAnswer(call -> learned.computeIfAbsent(call.<Player>getArgument(0).getUniqueId(), id -> new PlayerTalents()));
        when(talents.findTalent(any())).thenAnswer(call -> trees.values().stream().map(t -> t.talent(call.getArgument(0))).filter(Objects::nonNull).findFirst().orElse(null));
        when(talents.getTalentTree(any())).thenAnswer(call -> trees.get(call.<TalentBranch>getArgument(0)));
        VisualStage stage = new VisualStage() {
            public UUID show(Player owner, String id, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority) {
                UUID shown = vfx.play(id, new VfxRuntime.Pose(owner.getUniqueId(), worldId, VisualStage.v(origin), VisualStage.v(direction), 0, null), VfxRuntime.Mode.COMBAT, effect, 42 + effects++, false, delay, priority);
                if (shown == null) refused++;
                return shown;
            }
            public void cancel(Player owner) { cancel(owner.getUniqueId()); }
            public UUID show(UUID owner, String id, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority) {
                V facing = VisualStage.v(direction);
                UUID shown = vfx.play(id, new VfxRuntime.Pose(owner, worldId, VisualStage.v(origin), facing, Math.atan2(-facing.x(), facing.z()), null, true), VfxRuntime.Mode.COMBAT, effect, 42 + effects++, false, delay, priority);
                if (shown == null) refused++;
                return shown;
            }
            public void cancel(UUID owner) { vfx.cancel(owner, VfxRuntime.Mode.COMBAT); }
        };
        hero = join(0, 0); hero.rgb = 0x4F7FB8; player = (Player) hero.body;
        hub = new TalentRuntimes(plugin, () -> stage, AllSeries::create, new Shields.Access() {
            public double amount(Player p) { return of(p).absorption; }
            public void amount(Player p, double value) { of(p).absorption = value; }
            public void capacity(Player p, double own) {}
        }, new Summons.Bodies() {
            public <T extends Mob> T spawn(Class<T> type, Location at, Consumer<T> dress) {
                Fighter made = add(type, kind(type), at); made.maxHealth = made.health = 20; made.rgb = 0x6FA06F;
                T body = type.cast(made.body); dress.accept(body); return body;
            }
        });
        when(plugin.getTalentRuntimes()).thenReturn(hub);
        combat = new MonsterCombat(plugin, () -> stage, mob -> HIT);
        when(plugin.getMonsterCombat()).thenReturn(combat);
        hub.of(branch).validate(tree);
        PlayerTalents own = talents.getPlayerTalents(player);
        for (Talent talent : tree.talents().values()) own.setTalentLevel(talent.id(), Math.min(rank, talent.maxRank()));
    }
    private static EntityType kind(Class<?> type) { for (EntityType kind : EntityType.values()) if (kind.getEntityClass() == type) return kind; return EntityType.ZOMBIE; }
    private Fighter add(Class<? extends LivingEntity> type, EntityType kind, Location at) {
        Fighter made = new Fighter(type, kind, at.clone()); made.at.setWorld(world); fighters.add(made); return made;
    }
    private Fighter of(Entity entity) { return fighters.stream().filter(f -> f.body == entity).findFirst().orElseThrow(); }
    private Fighter join(double x, double z) { Fighter made = add(Player.class, EntityType.PLAYER, new Location(null, x, FLOOR, z, 0, 0)); made.maxHealth = made.health = 100; return made; }

    // ---- building the scene

    /** An enemy that takes endless damage without dying. */
    public Fighter foe(double x, double z) { return add(Zombie.class, EntityType.ZOMBIE, new Location(world, x, FLOOR, z, 180, 0)); }
    /** A friend of the hero; friendship comes from the party test. */
    public Fighter friend(double x, double z) { Fighter made = join(x, z); made.rgb = 0x5FB08F; hub.targeting().party((a, b) -> true); return made; }
    /** A monster that is after the hero. Its abilities run in {@link #combat}; hits on players are counted in ordinary hits. */
    public Fighter monster(Class<? extends Mob> type, EntityType kind, double x, double z) {
        Fighter made = add(type, kind, new Location(world, x, FLOOR, z, 180, 0));
        made.memory.put("Target", player);
        return made;
    }
    /** Writes what happened since keepFrames was set as target/vfx-sheets/folder/name.png. */
    public void picture(String folder, String name, String view, int... wanted) {
        try { VfxSheet.write(java.nio.file.Path.of("target/vfx-sheets", folder, name + (view.isBlank() ? "" : "_" + view) + ".png"), name, frames, wanted.length == 0 ? null : wanted, view, FLOOR); }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }
    public void wall(double x1, double z1, double x2, double z2, double height) { walls.add(new BoundingBox(x1, FLOOR, z1, x2, FLOOR + height, z2)); }
    /** 0 looks along +z, 90 along -x. Positive pitch looks down. */
    public void look(double yaw, double pitch) { hero.at.setYaw((float) yaw); hero.at.setPitch((float) pitch); }
    public void lookAt(Fighter target) {
        Vector d = target.box().getCenter().subtract(hero.eye().toVector());
        look(Math.toDegrees(Math.atan2(-d.getX(), d.getZ())), -Math.toDegrees(Math.atan2(d.getY(), Math.hypot(d.getX(), d.getZ()))));
    }

    // ---- acting

    /** Casts without asking for mana or cooldown. */
    public boolean cast(String id) {
        Talent talent = Objects.requireNonNull(tree.talent(id), id);
        skill = id;
        return hub.cast(player, talent, talents.getPlayerTalents(player).getTalentLevel(id));
    }
    /** Presses the same skill a second time. False when its first use offers nothing any more. */
    public boolean again(String id) { skill = id; return hub.again(player, tree.talent(id)); }
    public boolean open(String id) { return hub.open(player, tree.talent(id)); }
    public void swing() { for (TalentRuntime runtime : hub.all()) runtime.swung(player); }
    public void crouch(boolean down) { hero.memory.put("sneaking", down); for (TalentRuntime runtime : hub.all()) runtime.crouched(player, down); }
    /** An ordinary weapon hit that landed. */
    public void basic(Fighter target) { hub.basicHit(player, target.body, 20); }
    /** A whole ordinary attack: the arm, the weapon's own damage worth half a second, and the hit. */
    public void strike(Fighter target) { swing(); if (target.dead()) return; target.health = Math.max(1, target.health - DPS / 2); basic(target); }
    /** Presses one of the keys 1 to 4 (here 0 to 3) while a skill has taken them over. */
    public boolean press(int key) { return hub.press(player, key); }
    public boolean flying() { return Boolean.TRUE.equals(hero.memory.get("AllowFlight")); }
    /** How many times as large as usual the hero is. */
    public double scale() { return player.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue(); }
    public void basics(Fighter target, int times) { for (int i = 0; i < times; i++) { basic(target); tick(10); } }
    /** The hero lost health to this attacker. */
    public void hurt(Fighter attacker, double amount) { hero.health = Math.max(1, hero.health - amount); hub.hurt(player, attacker.body, amount); }
    /** A friend dies and looks at the death screen. */
    public void fall(Fighter friend) { friend.health = 0; friend.die(null); }
    public void kill(Fighter target) { target.health = 0; target.die(player); }
    public long now() { return now; }
    public void tick(int times) { for (int i = 0; i < times; i++) tick(); }
    private void tick() {
        now++;
        hub.tick();
        combat.tick();
        for (Fighter fighter : List.copyOf(fighters)) fighter.move();
        vfx.tick();
        // In a real server a broken effect only writes a line into the console and is gone.
        if (!recorder.failures.isEmpty()) throw new AssertionError("an effect broke: " + recorder.failures);
        var stats = vfx.stats();
        worstModels = Math.max(worstModels, stats.models()); rejectedModels += stats.rejectedModels(); rejectedSamples += stats.rejectedSamples();
        var frame = recorder.capture(fighters.stream().filter(Fighter::shown).map(f -> new VfxSheet.Figure(VisualStage.v(f.at), f.width * f.grown(), f.height * f.grown(), Math.toRadians(-f.at.getYaw()), Math.toRadians(f.at.getPitch()), f.rgb)).toList());
        if (keepFrames) frames.add(frame);
    }
    /** Runs until no effect is left, or for the given number of ticks. */
    public void settle(int most) { for (int i = 0; i < most && (i < 5 || vfx.stats().active() > 0); i++) tick(); }

    // ---- the world

    private boolean blocked(BoundingBox box) { return box.getMinY() < FLOOR - .001 || walls.stream().anyMatch(box::overlaps); }
    private Object world(InvocationOnMock call) throws Throwable {
        Object[] a = call.getArguments();
        switch (call.getMethod().getName()) {
            case "getUID": return worldId; case "getName": return "arena"; case "isChunkLoaded": return true; case "getPVP": return false;
            case "getMinHeight": return -64; case "getMaxHeight": return 320;
            case "getWorldBorder": return mock(WorldBorder.class, withSettings().stubOnly().defaultAnswer(c -> c.getMethod().getName().equals("isInside") ? true : RETURNS_DEFAULTS.answer(c)));
            case "getBlockAt": {
                int x, y, z;
                if (a[0] instanceof Location l) { x = l.getBlockX(); y = l.getBlockY(); z = l.getBlockZ(); } else { x = (int) a[0]; y = (int) a[1]; z = (int) a[2]; }
                return block(x, y, z);
            }
            case "dropItemNaturally": drops.add((org.bukkit.inventory.ItemStack) a[1]); return null;
            case "getHighestBlockYAt": return (int) FLOOR - 1;
            case "rayTraceBlocks": return ray(((Location) a[0]).toVector(), ((Vector) a[1]).clone().normalize(), (double) a[2]);
            case "getNearbyEntities": {
                BoundingBox area = a[0] instanceof BoundingBox box ? box : BoundingBox.of(((Location) a[0]).toVector(), (double) a[1], (double) a[2], (double) a[3]);
                List<Entity> found = new ArrayList<>();
                for (Fighter f : fighters) if (!f.removed && f.box().overlaps(area)) found.add(f.body);
                return found;
            }
            case "getNearbyPlayers": {
                Location at = (Location) a[0]; double radius = (double) a[1];
                List<Player> found = new ArrayList<>();
                for (Fighter f : fighters) if (!f.dead() && f.body instanceof Player p && f.at.distance(at) <= radius) found.add(p);
                return found;
            }
            case "hasCollisionsIn": return blocked((BoundingBox) a[0]);
            case "getPlayers": return fighters.stream().filter(f -> !f.removed && f.body instanceof Player).map(f -> f.body).toList();
            case "getEntities", "getLivingEntities": return fighters.stream().filter(f -> !f.removed).map(f -> f.body).toList();
            default: return RETURNS_DEFAULTS.answer(call);
        }
    }
    private Block block(int x, int y, int z) {
        boolean full = y < FLOOR || walls.stream().anyMatch(w -> w.contains(x + .5, y + .5, z + .5));
        return mock(Block.class, withSettings().stubOnly().defaultAnswer(call -> switch (call.getMethod().getName()) {
            case "isPassable", "isEmpty" -> !full; case "isSolid" -> full; case "isLiquid" -> false;
            case "getType" -> full ? Material.STONE : Material.AIR;
            case "getBoundingBox" -> full ? new BoundingBox(x, y, z, x + 1, y + 1, z + 1) : new BoundingBox();
            case "getX" -> x; case "getY" -> y; case "getZ" -> z; case "getWorld" -> world;
            case "getLightFromSky" -> (byte) skyLight;
            case "getLocation" -> new Location(world, x, y, z);
            case "getRelative" -> call.getArgument(0) instanceof BlockFace face ? block(x + face.getModX(), y + face.getModY(), z + face.getModZ()) : block(x + (int) call.getArgument(0), y + (int) call.getArgument(1), z + (int) call.getArgument(2));
            default -> RETURNS_DEFAULTS.answer(call);
        }));
    }
    private RayTraceResult ray(Vector from, Vector unit, double range) {
        RayTraceResult best = null; double distance = range;
        if (unit.getY() < -1e-9) {
            double d = (FLOOR - from.getY()) / unit.getY();
            if (d >= 0 && d <= distance) { distance = d; best = new RayTraceResult(from.clone().add(unit.clone().multiply(d)), BlockFace.UP); }
        }
        for (BoundingBox wall : walls) {
            RayTraceResult hit = wall.rayTrace(from, unit, distance);
            if (hit != null && hit.getHitPosition().distance(from) <= distance) { distance = hit.getHitPosition().distance(from); best = hit; }
        }
        return best;
    }
}
