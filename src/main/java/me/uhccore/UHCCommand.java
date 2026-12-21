package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UHCCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS =
            List.of("start", "stop", "pvp", "tprandom", "scenario", "reset", "reload");
    private static final List<String> SCENARIOS = List.of("cutclean", "timebomb");
    private static final List<String> RESETS = List.of("kills", "teams", "all");

    private final UHCPlugin plugin;

    public UHCCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    private World worldFor(CommandSender sender) {
        return sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
    }

    private void help(CommandSender sender) {
        for (String line : plugin.lang().list("uhc.help")) {
            sender.sendMessage(UHCPlugin.color(line));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                String error = plugin.game().start(worldFor(sender));
                if (error != null) {
                    plugin.send(sender, error);
                }
            }
            case "stop" -> {
                plugin.game().stop();
                plugin.msg(sender, "uhc.stopped");
                plugin.scoreboard().updateAll();
            }
            case "pvp" -> {
                if (args.length < 2) {
                    String state = plugin.isPvp() ? plugin.tr("scoreboard.pvp-on") : plugin.tr("scoreboard.pvp-off");
                    plugin.msg(sender, "uhc.pvp-status", "state", state);
                } else if (args[1].equalsIgnoreCase("on")) {
                    plugin.announcePvp(true);
                } else if (args[1].equalsIgnoreCase("off")) {
                    plugin.announcePvp(false);
                } else {
                    plugin.msg(sender, "uhc.pvp-usage");
                }
            }
            case "tprandom" -> {
                int count = plugin.game().teleportAll(worldFor(sender));
                if (count < 0) {
                    plugin.msg(sender, "uhc.tp-overworld");
                } else {
                    plugin.msg(sender, "uhc.tp-done", "count", String.valueOf(count));
                }
            }
            case "scenario" -> scenario(sender, args);
            case "reset" -> reset(sender, args);
            case "reload" -> {
                plugin.reloadAll();
                plugin.msg(sender, "general.reloaded");
            }
            default -> help(sender);
        }
        return true;
    }

    private void reset(CommandSender sender, String[] args) {
        String what = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "all";
        switch (what) {
            case "kills" -> {
                plugin.resetKills();
                plugin.msg(sender, "uhc.reset-kills");
            }
            case "teams" -> {
                plugin.resetTeams();
                plugin.msg(sender, "uhc.reset-teams");
            }
            case "all" -> {
                plugin.resetKills();
                plugin.resetTeams();
                plugin.msg(sender, "uhc.reset-all");
            }
            default -> {
                plugin.msg(sender, "uhc.reset-usage");
                return;
            }
        }
        plugin.scoreboard().updateAll();
    }

    private void scenario(CommandSender sender, String[] args) {
        if (args.length < 2 || !SCENARIOS.contains(args[1].toLowerCase(Locale.ROOT))) {
            plugin.msg(sender, "uhc.scenario-status",
                    "cutclean", state("cutclean"), "timebomb", state("timebomb"));
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        boolean value;
        if (args.length >= 3 && args[2].equalsIgnoreCase("on")) {
            value = true;
        } else if (args.length >= 3 && args[2].equalsIgnoreCase("off")) {
            value = false;
        } else {
            value = !plugin.getConfig().getBoolean("scenarios." + name, false);
        }
        plugin.getConfig().set("scenarios." + name, value);
        plugin.broadcast(plugin.tr("uhc.scenario-changed", "name", name,
                "state", plugin.tr(value ? "general.enabled" : "general.disabled")));
    }

    private String state(String name) {
        return plugin.tr(plugin.getConfig().getBoolean("scenarios." + name, false)
                ? "general.enabled" : "general.disabled");
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.startsWith(prefix.toLowerCase(Locale.ROOT))) {
                out.add(o);
            }
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("pvp")) {
            return filter(List.of("on", "off"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("scenario")) {
            return filter(SCENARIOS, args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            return filter(RESETS, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("scenario")) {
            return filter(List.of("on", "off"), args[2]);
        }
        return List.of();
    }
}
