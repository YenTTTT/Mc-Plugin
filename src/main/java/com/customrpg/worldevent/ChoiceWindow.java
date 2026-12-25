package com.customrpg.worldevent;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.*;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.*;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.logging.Level;

/** The question in a window of the game, and once more in the chat for whoever closed it. */
final class ChoiceWindow implements Choices {
    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build();
    private final Plugin plugin;
    ChoiceWindow(Plugin plugin) { this.plugin = plugin; }

    @Override public void ask(Player player, Component who, String question, List<String> answers, IntConsumer picked) {
        player.sendMessage(who.append(Component.text("：", NamedTextColor.GRAY)).append(Component.text(question, NamedTextColor.WHITE)));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            int number = i;
            player.sendMessage(Component.text("　▸ ", NamedTextColor.GRAY).append(Component.text(answers.get(i), NamedTextColor.AQUA)).clickEvent(ClickEvent.callback(audience -> pick(picked, number), ONCE)));
            buttons.add(ActionButton.builder(Component.text(answers.get(i))).width(200).action(DialogAction.customClick((answer, audience) -> pick(picked, number), ONCE)).build());
        }
        try {
            var base = DialogBase.builder(who).canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE).body(List.of(DialogBody.plainMessage(Component.text(question), 260))).build();
            player.showDialog(Dialog.create(made -> made.empty().base(base).type(DialogType.multiAction(buttons).columns(1).build())));
        } catch (RuntimeException error) { plugin.getLogger().log(Level.WARNING, "[WorldEvents] 問題的視窗打不開，聊天欄也有同一個問題可以答", error); }
    }
    private void pick(IntConsumer picked, int number) { plugin.getServer().getScheduler().runTask(plugin, () -> picked.accept(number)); }
}
