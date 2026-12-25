package com.customrpg.worldevent;

import com.customrpg.crown.*;
import com.customrpg.hud.Sidebar;
import com.customrpg.managers.ConfigManager;
import com.customrpg.mobs.Field;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.world.Zone;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.nio.file.*;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A flat world in which events really run: monsters spawn and die, effects are drawn and recorded, time passes. */
final class EventField {
    static final long START = 1_000_000_000_000L;
    final Field field = new Field();
    final VfxSheet.Recorder recorder = new VfxSheet.Recorder();
    final VfxRuntime vfx = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
    final List<VfxSheet.Frame> frames = new ArrayList<>();
    final Path folder;
    final WorldEventManager events;
    final Sidebar sidebar = mock(Sidebar.class);
    final YamlConfiguration config;
    boolean keepFrames;
    /** Pictures only show what is this near to somebody, if given. */
    Field.Creature focus;
    double focusRange = 8;
    /** What the sun says when the field begins. */
    long dawn = 13000;
    /** Which answer players give, or -1 for none. */
    int answer = -1;
    private int shown;

    EventField(Path folder) { this(folder, yaml()); }
    EventField(Path folder, YamlConfiguration config) {
        this.folder = folder;
        this.config = config;
        var plugin = field.plugin;
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        var files = mock(ConfigManager.class);
        when(plugin.getConfigManager()).thenReturn(files);
        when(files.getConfig("config/world_events.yml")).thenAnswer(call -> this.config);
        when(plugin.getSidebar()).thenReturn(sidebar);
        when(plugin.getShops()).thenReturn(mock(com.customrpg.items.shop.Shops.class));
        when(plugin.getManaManager()).thenReturn(mock(com.customrpg.managers.ManaManager.class));
        when(field.world.getSpawnLocation()).thenAnswer(call -> field.at(0, 0));
        when(field.world.getTime()).thenAnswer(call -> time());
        when(field.server.getScheduler().runTask(any(), any(Runnable.class))).thenAnswer(call -> field.server.getScheduler().runTaskLater(field.plugin, call.<Runnable>getArgument(1), 1));
        when(field.zones.getZone(any())).thenReturn(new Zone("wild", "野外", Zone.Kind.WILD, 8, 12, "", ""));
        var hub = mock(TalentRuntimes.class);
        when(plugin.getTalentRuntimes()).thenReturn(hub);
        when(hub.targeting()).thenReturn(new Targeting(plugin));
        when(hub.controls()).thenReturn(mock(Controls.class));
        when(hub.stealth()).thenReturn(mock(Stealth.class));
        VisualStage stage = new VisualStage() {
            @Override public UUID show(Player owner, String id, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority) { return show(owner.getUniqueId(), id, origin, direction, effect, delay, priority); }
            @Override public void cancel(Player owner) { cancel(owner.getUniqueId()); }
            @Override public UUID show(UUID owner, String id, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority) {
                var facing = VisualStage.v(direction);
                shown(id, origin);
                return vfx.play(id, new VfxRuntime.Pose(owner, origin.getWorld().getUID(), VisualStage.v(origin), facing, Math.atan2(-facing.x(), facing.z()), null, true),
                        VfxRuntime.Mode.COMBAT, effect, 42 + shown++, false, delay, priority);
            }
            @Override public void cancel(UUID owner) { vfx.cancel(owner, VfxRuntime.Mode.COMBAT); }
        };
        var combat = new MonsterCombat(plugin, () -> stage, mob -> 10);
        when(plugin.getMonsterCombat()).thenReturn(combat);
        combat.start();
        field.listen(combat);
        events = new WorldEventManager(plugin, () -> START + field.now * 50);
        when(plugin.getWorldEventManager()).thenReturn(events);
        events.choices((player, who, question, answers, picked) -> { if (answer >= 0) picked.accept(answer); });
    }
    long time() { return dawn + field.now; }
    static YamlConfiguration yaml() { return YamlConfiguration.loadConfiguration(Path.of("src/main/resources/config/world_events.yml").toFile()); }
    /** The same field as if it were the story map. */
    EventField story() {
        var crown = mock(CrownWorld.class);
        var map = CrownFiles.map();
        when(field.plugin.getCrownWorld()).thenReturn(crown);
        when(crown.is(any())).thenReturn(true);
        when(crown.active()).thenReturn(true);
        when(crown.map()).thenReturn(map);
        when(crown.data()).thenReturn(map.data());
        when(field.zones.getZone(any())).thenAnswer(call -> { Location at = call.getArgument(0); return map.zone(at.getX(), at.getY(), at.getZ()); });
        when(field.zones.isSafeZone(any())).thenAnswer(call -> { Location at = call.getArgument(0); return map.zone(at.getX(), at.getY(), at.getZ()).safe(); });
        return this;
    }
    Field.Creature join(double x, double z, int level) {
        var made = field.join(x, z);
        field.levels.put(made.id, level);
        return made;
    }
    void tick(int times) {
        for (int i = 0; i < times; i++) {
            field.tick(1);
            vfx.tick();
            var frame = recorder.capture(field.creatures.stream().filter(c -> !c.removed && c.health > 0 && c.body instanceof org.bukkit.entity.LivingEntity)
                    .map(c -> new VfxSheet.Figure(VisualStage.v(c.at), .6, 1.9, Math.toRadians(-c.at.getYaw()), c.body instanceof Player ? 0x4F7FB8 : 0x8A8E98)).toList());
            if (keepFrames) frames.add(focus == null ? frame : close(frame, VisualStage.v(focus.at)));
        }
    }
    private VfxSheet.Frame close(VfxSheet.Frame frame, VfxMath.V at) {
        return new VfxSheet.Frame(frame.age(), frame.bodies().stream().filter(b -> b.at().sub(at).length() < focusRange).toList(), frame.motes().stream().filter(m -> m.at().sub(at).length() < focusRange).toList(),
                frame.figures().stream().filter(f -> f.feet().sub(at).length() < focusRange).toList());
    }
    void seconds(int count) { tick(count * 20); }
    WorldEvent begin(String id, Field.Creature here) {
        String refusal = events.start(id, here.player());
        if (refusal != null) throw new AssertionError(refusal);
        return events.running().getLast();
    }
    /** One foe of the event falls to this player. */
    boolean slay(WorldEvent event, Field.Creature hero) {
        for (Field.Creature foe : field.monsters()) if (event.foe(foe.body)) {
            var body = (org.bukkit.entity.LivingEntity) foe.body;
            field.credit.record(body, hero.player(), 50);
            field.credit.slain(body, field.mobs.getCustomMobKey(body), field.mobs.getMobTier(body), field.mobs.getMobLevel(body), hero.player());
            field.kill(foe, hero.player());
            return true;
        }
        return false;
    }
    private final Map<Location, Long> starts = new LinkedHashMap<>();
    private void shown(String id, Location at) { if (id.endsWith("_star") || id.endsWith("_post")) starts.put(at.clone(), field.now); }
    /** Where stars lie that can still be caught, oldest first. */
    List<Location> stars(WorldEvent event) { return starts.entrySet().stream().filter(entry -> field.now - entry.getValue() < 105 && field.now - entry.getValue() > 10).map(entry -> entry.getKey().clone()).toList(); }
    List<Location> posts() { return starts.keySet().stream().map(Location::clone).toList(); }
    void picture(String name, String view, double ground, int... wanted) {
        try { VfxSheet.write(Path.of("target/vfx-sheets/events", name + (view.isBlank() ? "" : "_" + view) + ".png"), name, frames, wanted, view, ground); }
        catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }
    /** Nothing but the players is left: no body, no effect, no task that still fires. */
    List<String> leftovers() {
        List<String> left = new ArrayList<>();
        for (var creature : field.creatures) if (!creature.removed && !(creature.body instanceof Player)) left.add(creature.type.getSimpleName());
        vfx.tick();
        if (vfx.stats().active() > 0) left.add(vfx.stats().active() + " effects");
        if (recorder.models() > 0) left.add(recorder.models() + " models");
        return left;
    }
    List<String> trouble() {
        List<String> trouble = new ArrayList<>(recorder.failures);
        trouble.addAll(recorder.unknown);
        field.log.stream().filter(line -> line.contains("出錯") || line.contains("沒有收乾淨")).forEach(trouble::add);
        return trouble;
    }
}
