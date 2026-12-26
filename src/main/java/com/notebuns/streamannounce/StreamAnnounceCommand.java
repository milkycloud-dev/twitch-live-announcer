/*
 * © 2026 milkydev.xyz · Inflexus.world · All Rights Reserved in original contributions.
 * No unauthorised copying, decompilation, reverse engineering, derivatives or AI/LLM
 * scraping and adaptation. Prior grants, upstream rights and legal exceptions apply.
 * https://inflexus.world/abuse
 */
package com.notebuns.streamannounce;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** /streamannounce reload | check | status */
final class StreamAnnounceCommand implements CommandExecutor, TabCompleter {

    private final StreamAnnounce plugin;

    StreamAnnounceCommand(StreamAnnounce plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("streamannounce.admin")) {
            sender.sendMessage("§cНет прав.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§d/streamannounce §freload§7|§fcheck§7|§fstatus");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                plugin.reloadAll();
                sender.sendMessage("§aStreamAnnounce перезагружен. Стримеров: §f" + plugin.getStreamers().size());
                break;
            case "check":
                sender.sendMessage("§7Проверяю Twitch...");
                plugin.forceCheck(sender);
                break;
            case "status":
                plugin.sendStatus(sender);
                break;
            default:
                sender.sendMessage("§d/streamannounce §freload§7|§fcheck§7|§fstatus");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("streamannounce.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            List<String> options = List.of("reload", "check", "status");
            String typed = args[0].toLowerCase(Locale.ROOT);
            return options.stream().filter(option -> option.startsWith(typed)).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }
}
