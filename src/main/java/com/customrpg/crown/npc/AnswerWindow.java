package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import com.customrpg.crown.npc.NpcService.Choice;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.*;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.*;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.logging.Level;

/** Answers as clickable lines in the chat, and at the same time as buttons in a window of the game. */
final class AnswerWindow implements Answers {
    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build();
    private final CustomRPG plugin;
    private boolean broken;
    AnswerWindow(CustomRPG plugin) { this.plugin = plugin; }

    @Override public void show(Player player, Component speaker, Component said, List<Choice> choices, IntConsumer picked) {
        for (int i = 0; i < choices.size(); i++) {
            int number = i;
            Component line = Component.text("　▸ ", NamedTextColor.GRAY).append(Component.text(choices.get(i).text(), NamedTextColor.AQUA));
            if (!hover(choices.get(i)).equals(Component.empty())) line = line.hoverEvent(HoverEvent.showText(hover(choices.get(i))));
            player.sendMessage(line.clickEvent(ClickEvent.callback(audience -> pick(picked, number), ONCE)));
        }
        if (broken) return;
        try { player.showDialog(window(speaker, said, choices, picked)); }
        catch (RuntimeException | LinkageError error) {
            broken = true;
            plugin.getLogger().log(Level.WARNING, "[Crown] 對話視窗打不開，之後的回答只出現在聊天欄", error);
        }
    }
    private Dialog window(Component speaker, Component said, List<Choice> choices, IntConsumer picked) {
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            int number = i;
            buttons.add(ActionButton.builder(Component.text(choices.get(i).text())).tooltip(hover(choices.get(i))).width(240)
                    .action(DialogAction.customClick((answer, audience) -> pick(picked, number), ONCE)).build());
        }
        var base = DialogBase.builder(speaker).canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE);
        if (!said.equals(Component.empty())) base.body(List.of(DialogBody.plainMessage(said, 260)));
        var content = base.build();
        return Dialog.create(factory -> factory.empty().base(content).type(DialogType.multiAction(buttons).columns(1).build()));
    }
    private static Component hover(Choice choice) {
        return choice.hover() == null || choice.hover().isBlank() ? Component.empty() : Component.text(choice.hover(), NamedTextColor.GRAY);
    }
    /** The click arrives from the network; the answer belongs to the next tick of the server. */
    private void pick(IntConsumer picked, int number) { plugin.getServer().getScheduler().runTask(plugin, () -> picked.accept(number)); }
}
