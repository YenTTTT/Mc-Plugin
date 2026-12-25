package com.customrpg.worldevent;

import com.customrpg.mobs.Field;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/** Pictures of the big moments: -Dtest=EventSheets -Dvfx.sheets=events -Dvfx.textures=... */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "events")
class EventSheets {
    @TempDir Path folder;
    private EventField world;
    @BeforeEach void start() { world = new EventField(folder); world.events.start(); }
    /** The writer has to be done before the folder goes. */
    @AfterEach void theWriterIsDone() { if (world != null) world.events.shutdown(); }

    private Field.Creature hero;
    private WorldEvent event;
    private void begin(String id, double x, double z) { hero = world.join(x, z, 20); event = world.begin(id, hero); }
    private void roll() { world.frames.clear(); world.keepFrames = true; }
    private Location at(double x, double z) { return event.site().at().add(x, 0, z); }
    private void carry(Location goal) {
        hero.memory.put("Sneaking", true);
        for (int i = 0; i < 60 && hero.at.distance(goal) > 1.6; i++) { hero.at.add(goal.toVector().subtract(hero.at.toVector()).normalize().multiply(.9)); world.tick(4); }
        hero.at.setDirection(goal.toVector().subtract(hero.at.toVector()).setY(0));
    }

    @Test void raid() {
        begin("faceless_raid", 4, 3);
        roll();
        world.seconds(8);
        world.picture("raid", "", 64, 25, 45, 70, 78, 84, 110);
    }
    @Test void meteor() {
        begin("meteor", 4, 3);
        hero.at = at(9, 9);
        world.tick(22 * 20 - 27);
        roll();
        world.seconds(5);
        world.picture("meteor_fall", "", 64, 4, 12, 20, 26, 30, 36, 46, 90);
        for (int i = 0; i < 90 && world.field.monsters().stream().noneMatch(m -> "meteor_core_guardian".equals(world.field.mobs.getCustomMobKey(m.body))); i++) { while (world.slay(event, hero)); world.seconds(1); }
        roll();
        world.seconds(5);
        world.picture("meteor_guardian", "", 64, 4, 14, 50, 80);
    }
    @Test void count() {
        world.dawn = 22000;
        hero = world.join(3, 5, 20);
        world.vfx.play("rise", new VfxRuntime.Pose(hero.id, hero.at.getWorld().getUID(), new VfxMath.V(0, 64, 0), VfxMath.V.FORWARD, 0, null, true), VfxRuntime.Mode.COMBAT, com.customrpg.worldevent.kinds.EventPictures.hand(), 1, false, 0, 1);
        world.vfx.play("count", new VfxRuntime.Pose(hero.id, hero.at.getWorld().getUID(), new VfxMath.V(6, 64, 0), VfxMath.V.FORWARD, 0, null, true), VfxRuntime.Mode.COMBAT, com.customrpg.worldevent.kinds.EventPictures.count(), 1, false, 0, 1);
        roll();
        world.tick(80);
        world.picture("count", "", 64, 10, 18, 30, 44, 52, 60);
    }
    @Test void caravan() {
        begin("caravan", 2, 2);
        roll();
        world.seconds(10);
        for (int i = 0; i < 20; i++) { hero.at = world.field.all(Mule.class).getFirst().at.clone().add(3, 0, 1); world.tick(5); }
        world.picture("caravan_road", "side", 64, 40, 200, 260, 290);
        for (int i = 0; i < 400 && event.phase() != WorldEvent.Phase.AFTERMATH; i++) { hero.at = world.field.all(Mule.class).getFirst().at.clone().add(3, 0, 1); while (world.slay(event, hero)); world.seconds(1); }
        roll();
        world.seconds(5);
        world.picture("caravan_stall", "", 64, 8, 24, 70);
    }
    @Test void stars() {
        begin("star_night", 0, 0);
        for (int i = 0; i < 60 && world.stars(event).isEmpty(); i++) world.tick(1);
        hero.at = world.stars(event).getFirst().add(3, 0, 1);
        roll();
        world.tick(45);
        world.focus = hero;
        world.focusRange = 5;
        roll();
        world.tick(6);
        hero.at.add(-3, 0, -1);
        world.tick(30);
        world.picture("star", "", 64, 3, 8, 12, 18);
    }
    @Test void fog() {
        begin("fog_bell", 4, 3);
        hero.at = at(1, 4);
        roll();
        world.seconds(12);
        world.picture("fog", "front", 64, 30, 230);
        world.answer = 1;
        var counter = world.field.all(ArmorStand.class).getLast();
        hero.at = counter.at.clone().add(1, 0, 1);
        var click = org.mockito.Mockito.mock(org.bukkit.event.player.PlayerInteractEntityEvent.class);
        org.mockito.Mockito.when(click.getRightClicked()).thenReturn(counter.body);
        org.mockito.Mockito.when(click.getPlayer()).thenReturn(hero.player());
        org.mockito.Mockito.when(click.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND);
        world.field.call(click);
        roll();
        world.seconds(10);
        world.picture("fog_won", "", 64, 20, 60, 100, 160);
    }
    @Test void hen() {
        begin("hen_parade", 3, 3);
        world.seconds(4);
        world.focus = world.field.all(Chicken.class).getFirst();
        world.focusRange = 4;
        roll();
        world.tick(6);
        world.picture("hen_close", "side", 64, 1, 5);
        roll();
        for (int i = 0; i < 6; i++) { if (i == 1) hero.at = world.focus.at.clone().add(1, 0, 0); if (i == 2) hero.at.add(0, 0, 9); world.tick(10); }
        world.picture("hen", "", 64, 4, 8, 16, 24, 44, 56);
        for (int i = 0; i < 130 && world.focus.at.getY() < 64.6; i++) { hero.at = world.focus.at.clone().add(9, 0, 9); world.seconds(1); }
        world.focusRange = 14;
        roll();
        world.seconds(4);
        world.picture("hen_leaves", "", 64, 4, 24, 44, 60);
    }
    @Test void lamps() {
        begin("lamp_run", 2, 2);
        world.seconds(2);
        var posts = world.posts();
        carry(posts.get(0));
        world.focus = hero;
        world.focusRange = 13;
        hero.at.add(0, 0, 5);
        roll();
        hero.at.setDirection(posts.get(1).toVector().subtract(hero.at.toVector()).setY(0));
        world.seconds(12);
        world.picture("lamp_wind", "", 64, 30, 130, 156, 164, 172);
        world.focus = null;
        for (int round = 0; round < 12 && event.running(); round++) for (Location post : posts) if (event.running()) { carry(post); world.seconds(6); }
        roll();
        world.seconds(9);
        world.picture("lamp_won", "side", 64, 10, 50, 90, 150);
    }
}
