package com.customrpg.crown.road.side;

import com.customrpg.crown.CrownTags;
import com.customrpg.crown.StoryStage;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.Reward;
import com.customrpg.testing.TestItems;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A story stage with monsters and materials, and a player who knows how to do everything that side quests ask for. */
final class SideWalk {
    private static final Map<String, ItemMeta> MARKS = new HashMap<>();
    final StoryStage stage;
    final StoryStage.Hero hero;
    final Errands errands;
    /** No room for monsters anywhere. */
    boolean crowded;

    SideWalk(Path folder) { this(folder, UUID.randomUUID()); }
    SideWalk(Path folder, UUID id) {
        stage = new StoryStage(folder);
        var items = stage.plugin.getItemRefs();
        when(items.create(startsWith("material:"), anyInt())).thenAnswer(call -> item(call.getArgument(0), call.getArgument(1)));
        var mobs = stage.plugin.getMobManager();
        when(mobs.findSafeSpawnLocationExact(any(Location.class))).thenAnswer(call -> crowded ? null : call.getArgument(0));
        when(mobs.spawnReservedMob(anyString(), any(), anyInt(), any())).thenAnswer(call -> stage.world.spawn(call.<Location>getArgument(1), Zombie.class, call.<Consumer<Zombie>>getArgument(3)::accept));
        stage.start();
        errands = stage.crown.sideQuests().errands();
        hero = join("阿拾", id);
    }
    StoryStage.Hero join(String name, UUID id) {
        var joined = stage.join(name, id);
        joined.stats.setLevel(60);
        stage.crown.quests().set(joined.player, 41);
        // The ending would carry everybody off to the hall.
        joined.log().mark("scene.ended");
        joined.walk(new Location(stage.world, 300, 74, 300));
        stage.tick(40);
        return joined;
    }
    static ItemStack item(String ref, int amount) {
        if (ref.startsWith("vanilla:")) return TestItems.of(Objects.requireNonNull(Material.matchMaterial(ref.substring(8))), amount);
        ItemStack made = TestItems.of(Material.STONE, amount);
        made.setItemMeta(MARKS.computeIfAbsent(ref, key -> {
            ItemMeta mark = TestItems.of(Material.STONE, 1).getItemMeta();
            mark.displayName(net.kyori.adventure.text.Component.text(key));
            return mark;
        }));
        return made;
    }
    SideQuest quest(String id) { return errands.script().quests().get(id); }
    int at(SideQuest quest) { Now now = errands.now(hero.player, quest); return now == null ? -1 : now.index(); }
    Location npc(String id) { return errands.in(errands.script().places().npc(id)); }

    void talk(String npc) { talk(hero, npc); }
    void talk(StoryStage.Hero who, String npc) {
        who.choices = List.of();
        who.walk(npc(npc).add(1, 0, 1));
        stage.tick(40);
        who.click(npc);
        // The ferrymen also sell passages, so they ask first what it is about.
        if (who.choices.contains("我要過河。")) who.answer(who.choices.getFirst());
        stage.tick(400);
    }
    void accept(String id) {
        SideQuest quest = quest(id);
        assertTrue(errands.open(hero.player, quest), id + " is not offered");
        talk(quest.from());
        assertEquals(List.of(quest.yes(), quest.no()), hero.choices, id);
        hero.answer(quest.yes());
        stage.tick(3);
        assertEquals(0, at(quest), id);
    }
    /** Anything the side quests have put into the world, boards left out. */
    long left() {
        return stage.things.stream().filter(thing -> !thing.removed && CrownTags.owner(thing.entity).equals("side") && (thing.type != BlockDisplay.class) && !(thing.type == TextDisplay.class)
                && !(thing.type == Interaction.class && Float.valueOf(1.5f).equals(thing.memory.get("InteractionWidth")))).count();
    }
    List<StoryStage.Body> foes() { return stage.things.stream().filter(thing -> !thing.removed && thing.type == Zombie.class && CrownTags.owner(thing.entity).equals("side")).toList(); }
    void jump(StoryStage.Hero who) { stage.call(new PlayerJumpEvent(who.player, who.at.clone(), who.at.clone().add(0, .4, 0))); }
    Item drop(ItemStack stack) {
        Item dropped = mock(Item.class);
        when(dropped.getItemStack()).thenReturn(stack);
        stage.call(new PlayerDropItemEvent(hero.player, dropped));
        return dropped;
    }
    void pack(List<Reward.Entry> items) { for (var entry : items) hero.player.getInventory().addItem(item(entry.ref(), entry.min())); }

    /** Does what the present goal asks for, the way a player would. */
    void play(SideQuest quest) {
        Now now = errands.now(hero.player, quest);
        switch (now.task()) {
            case Talk t -> talk(t.npc());
            case Kill t -> { for (int i = errands.count(hero.player, quest); i < t.count(); i++) hero.slays(t.mobs().isEmpty() ? "any" : t.mobs().iterator().next(), t.area(), List.of(hero.player)); }
            case Elite t -> hero.slays(t.mob(), t.area(), List.of(hero.player));
            case Bring t -> {
                pack(t.items());
                talk(t.npc());
                for (var entry : t.items()) assertEquals(0, errands.satchel().count(hero.player, entry.ref()), quest.id() + " takes " + entry.ref());
            }
            case Visit t -> { hero.walk(t.at()); stage.tick(40); }
            case Find t -> { for (int i = 0; i < t.need(); i++) pick(t.at().get(i)); }
            case Carry t -> {
                if (!errands.burdens().holds(hero.player, quest)) { if (t.giver().isEmpty()) { hero.walk(t.from()); stage.tick(40); } else talk(t.giver()); }
                assertTrue(errands.burdens().holds(hero.player, quest), quest.id() + ": the load cannot be picked up");
                if (t.to().isEmpty()) { hero.walk(t.there()); stage.tick(40); } else talk(t.to());
            }
            case Guard t -> {
                hero.walk(t.at());
                for (int i = 0; i < 100 && errands.still(hero.player, now); i++) { stage.tick(20); foes().forEach(foe -> foe.removed = true); }
            }
            case Answer t -> {
                talk(t.npc());
                hero.answer(t.replies().stream().filter(Reply::right).findFirst().orElseThrow().text());
                stage.tick(600);
            }
            case Emote t -> {
                hero.walk(t.at());
                stage.tick(20);
                switch (t.act()) {
                    case SNEAK -> { hero.memory.put("Sneaking", true); stage.tick(20 * t.times()); hero.memory.remove("Sneaking"); }
                    case WAIT -> stage.tick(20 * t.times() + 40);
                    case JUMP -> { for (int i = 0; i < t.times(); i++) jump(hero); }
                    case DROP -> drop(item(t.item(), t.times()));
                }
            }
        }
        stage.tick(20);
    }
    void pick(com.customrpg.crown.CrownData.Point at) {
        hero.walk(at);
        stage.tick(20);
        hero.touch(hero.box(errands.in(at)));
    }
}
