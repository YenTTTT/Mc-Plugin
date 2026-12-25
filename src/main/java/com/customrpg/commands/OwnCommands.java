package com.customrpg.commands;

import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

/**
 * The texts of the game tell players to type /quest, /party and so on. Another plugin may know the same word and win
 * it, because it registers later. Once every plugin is there, the main names come back to this one; aliases do not.
 */
public final class OwnCommands implements Listener {
    private final JavaPlugin plugin;
    public OwnCommands(JavaPlugin plugin) { this.plugin = plugin; }

    @EventHandler public void onLoad(ServerLoadEvent event) {
        var known = plugin.getServer().getCommandMap().getKnownCommands();
        boolean changed = false;
        for (String name : plugin.getDescription().getCommands().keySet()) {
            PluginCommand ours = plugin.getCommand(name);
            Command there = known.get(name);
            // An alias in the owner's commands.yml is a decision, not an accident.
            if (ours == null || there == null || there == ours || there instanceof FormattedCommandAlias) continue;
            if (there instanceof PluginIdentifiableCommand other && other.getPlugin() == plugin) continue;
            known.put(name, ours);
            changed = true;
            plugin.getLogger().info("/" + name + " 這個指令跟 " + owner(there) + " 撞名，已經拿回來。" + elsewhere(there, name, known.containsKey(named(there, name))));
        }
        if (changed) plugin.getServer().getOnlinePlayers().forEach(Player::updateCommands);
    }
    private static String owner(Command command) {
        return command instanceof PluginIdentifiableCommand other && other.getPlugin() != null ? other.getPlugin().getName() : "別的插件";
    }
    private static String named(Command command, String name) { return owner(command).toLowerCase(Locale.ROOT) + ":" + name; }
    private static String elsewhere(Command command, String name, boolean there) {
        return there ? "那個插件的改打 /" + named(command, name) + "。" : "";
    }
}
