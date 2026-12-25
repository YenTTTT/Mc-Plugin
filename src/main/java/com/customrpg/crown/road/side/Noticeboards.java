package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.crown.road.side.Boards.Board;
import com.customrpg.rewards.Reward;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.util.*;

/** The boards themselves: two posts, a plank and three sheets of paper beside the waystone of every town. */
final class Noticeboards implements Listener {
    private static final double SHOWS = 56, REACH = 6;
    /** Where the board is tried, seen from the waystone. The first free place wins, so it stands at the same spot every time. */
    private static final int[][] PLACES = {{3, 1}, {-3, 1}, {3, -1}, {-3, -1}, {1, 3}, {-1, 3}, {1, -3}, {-1, -3}, {4, 2}, {-4, 2}, {4, -2}, {-4, -2}, {2, 4}, {-2, 4}, {2, -4}, {-2, -4},
            {5, 0}, {-5, 0}, {0, 5}, {0, -5}, {6, 2}, {-6, 2}, {2, 6}, {-2, 6}};
    private final CustomRPG plugin;
    private final Errands errands;
    private final Map<String, List<Entity>> stands = new HashMap<>();
    Noticeboards(CustomRPG plugin, Errands errands) { this.plugin = plugin; this.errands = errands; }

    void second(Collection<? extends Player> players) {
        for (Board board : errands.script().boards().boards().values()) {
            Location at = errands.in(board.at());
            boolean near = players.stream().anyMatch(player -> player.getLocation().distance(at) <= SHOWS);
            List<Entity> parts = stands.get(board.id());
            if (parts != null && (!near || parts.stream().anyMatch(part -> !part.isValid()))) { parts.forEach(Entity::remove); stands.remove(board.id()); parts = null; }
            if (parts == null && near && at.getWorld().isPositionLoaded(at)) stands.put(board.id(), build(board, spot(at)));
        }
    }
    /** Free ground beside the waystone, facing it. */
    private static Location spot(Location stone) {
        for (int[] step : PLACES) for (int rise : new int[]{0, 1, -1}) {
            Location at = stone.clone().add(step[0], rise, step[1]);
            Block feet = at.getBlock();
            if (feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable() && feet.getRelative(0, 2, 0).isPassable() && feet.getRelative(0, -1, 0).isSolid()) return facing(at, stone);
        }
        return facing(stone.clone().add(2, 0, 2), stone);
    }
    private static Location facing(Location at, Location to) { return at.setDirection(to.toVector().subtract(at.toVector()).setY(0)); }
    private List<Entity> build(Board board, Location at) {
        List<Entity> parts = new ArrayList<>();
        block(parts, at, "spruce_log", -.72f, 0, -.06f, .14f, 1.95f, .14f);
        block(parts, at, "spruce_log", .58f, 0, -.06f, .14f, 1.95f, .14f);
        block(parts, at, "spruce_planks", -.62f, .75f, -.03f, 1.24f, .95f, .08f);
        block(parts, at, "dark_oak_planks", -.85f, 1.9f, -.14f, 1.7f, .1f, .34f);
        block(parts, at, "white_concrete", -.5f, 1.05f, .05f, .3f, .42f, .02f);
        block(parts, at, "birch_planks", -.12f, .95f, .05f, .28f, .4f, .02f);
        block(parts, at, "white_concrete", .22f, 1.1f, .05f, .3f, .38f, .02f);
        parts.add(at.getWorld().spawn(at.clone().add(0, 2.25, 0), TextDisplay.class, sign -> {
            own(sign);
            sign.text(Component.text(board.name(), Errands.SKY));
            sign.setBillboard(Display.Billboard.CENTER);
            sign.setBackgroundColor(Color.fromARGB(0));
            sign.setShadowed(true);
        }));
        parts.add(at.getWorld().spawn(at, Interaction.class, box -> { own(box); box.setInteractionWidth(1.5f); box.setInteractionHeight(2); box.setResponsive(true); }));
        return parts;
    }
    private void block(List<Entity> parts, Location at, String block, float x, float y, float z, float wide, float high, float deep) {
        parts.add(at.getWorld().spawn(at, BlockDisplay.class, part -> {
            own(part);
            part.setBlock(plugin.getServer().createBlockData("minecraft:" + block));
            part.setTransformation(new Transformation(new Vector3f(x, y, z), new Quaternionf(), new Vector3f(wide, high, deep), new Quaternionf()));
        }));
    }
    private static void own(Entity entity) { entity.setPersistent(false); CrownTags.own(entity, "side"); }
    void clear() { stands.values().forEach(parts -> parts.forEach(Entity::remove)); stands.clear(); }

    @EventHandler public void onClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        for (var stand : stands.entrySet()) if (stand.getValue().getLast().equals(event.getRightClicked())) {
            event.setCancelled(true);
            if (event.getRightClicked().getLocation().distance(event.getPlayer().getLocation()) <= REACH) read(event.getPlayer(), errands.script().boards().boards().get(stand.getKey()));
            return;
        }
    }
    private void read(Player player, Board board) {
        if (board == null) return;
        var log = errands.crown().progress().of(player);
        var boards = errands.script().boards();
        var mine = boards.taken(log).stream().filter(quest -> quest.town().equals(board.id())).findFirst().orElse(null);
        if (log.step() < board.step()) { say(player, "紙上的字你都認得，但是村裡的人還不認得你。"); return; }
        if (boards.used(log, board)) {
            say(player, mine == null ? "今天的份你做完了。明天早上會貼新的。" : "你撕走了「" + mine.title() + "」。" + errands.now(player, mine).goal().text());
            return;
        }
        if (mine != null) say(player, "你上次撕走的「" + mine.title() + "」還沒做完。撕新的，舊的就算了。");
        int day = Boards.today();
        var choices = boards.choices(board, day);
        List<Choice> answers = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            SideQuest quest = choices.get(i);
            int pick = i;
            player.sendMessage(Component.text("◇ " + quest.title(), Errands.SKY).append(Component.text("　" + quest.level() + " 級　" + quest.goals().getFirst().text(), NamedTextColor.GRAY)));
            int pay = quest.reward().items().stream().filter(entry -> entry.ref().equals("vanilla:emerald")).mapToInt(Reward.Entry::min).sum();
            answers.add(new Choice(quest.title() + "（" + pay + " 顆綠寶石）", quest.goals().getFirst().text(), () -> take(player, board, day, pick)));
        }
        answers.add(new Choice("先看看就好。", "", () -> {}));
        errands.crown().npcs().ask(player, board.name(), answers);
    }
    private void take(Player player, Board board, int day, int pick) {
        var log = errands.crown().progress().of(player);
        var boards = errands.script().boards();
        // The answer may come late: after midnight, or a second time.
        if (day != Boards.today() || boards.used(log, board)) { say(player, "那張紙已經被風吹走了。"); return; }
        boards.taken(log).stream().filter(quest -> quest.town().equals(board.id())).forEach(old -> errands.set(player, old, 0));
        boards.take(log, board, pick);
        errands.accept(player, boards.choices(board, day).get(pick));
    }
    private static void say(Player player, String text) { player.sendMessage(Component.text(text, NamedTextColor.GRAY)); }
}
