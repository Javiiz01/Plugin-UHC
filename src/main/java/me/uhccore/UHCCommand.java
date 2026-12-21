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

    private final UHCPlugin plugin;

    public UHCCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    private World worldFor(CommandSender sender) {
        return sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
    }

    private void help(CommandSender sender) {
        plugin.send(sender, "&eComandos de administración:");
        sender.sendMessage(UHCPlugin.color("&f/uhc start &7- Reparte, congela, cuenta atrás y empieza"));
        sender.sendMessage(UHCPlugin.color("&f/uhc stop &7- Detiene la partida"));
        sender.sendMessage(UHCPlugin.color("&f/uhc pvp <on|off> &7- on activa el PvP, off lo desactiva"));
        sender.sendMessage(UHCPlugin.color("&f/uhc tprandom &7- Teletransporte aleatorio de todos"));
        sender.sendMessage(UHCPlugin.color("&f/uhc scenario <cutclean|timebomb> [on|off] &7- Escenarios"));
        sender.sendMessage(UHCPlugin.color("&f/uhc reset &7- Reinicia kills y equipos"));
        sender.sendMessage(UHCPlugin.color("&f/uhc reload &7- Recarga la configuración"));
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
                plugin.send(sender, "&ePartida detenida.");
                plugin.scoreboard().updateAll();
            }
            case "pvp" -> {
                boolean enable;
                if (args.length < 2) {
                    plugin.send(sender, "&eEl PvP está " + (plugin.isPvp() ? "&aACTIVO" : "&cINACTIVO")
                            + "&e. Usa &f/uhc pvp on &epara activarlo o &f/uhc pvp off &epara desactivarlo.");
                    return true;
                } else if (args[1].equalsIgnoreCase("on")) {
                    enable = true;
                } else if (args[1].equalsIgnoreCase("off")) {
                    enable = false;
                } else {
                    plugin.send(sender, "&cUso: /uhc pvp <on|off>");
                    return true;
                }
                plugin.announcePvp(enable);
            }
            case "tprandom" -> {
                int count = plugin.game().teleportAll(worldFor(sender));
                if (count < 0) {
                    plugin.send(sender, "&cEl tp random solo funciona en el overworld.");
                } else {
                    plugin.send(sender, "&aSe teletransportaron " + count + " jugadores.");
                }
            }
            case "scenario" -> scenario(sender, args);
            case "reset" -> {
                plugin.resetAll();
                plugin.scoreboard().updateAll();
                plugin.send(sender, "&aKills y equipos reiniciados.");
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.scoreboard().updateAll();
                plugin.send(sender, "&aConfiguración recargada.");
            }
            default -> help(sender);
        }
        return true;
    }

    private void scenario(CommandSender sender, String[] args) {
        if (args.length < 2 || !SCENARIOS.contains(args[1].toLowerCase(Locale.ROOT))) {
            plugin.send(sender, "&eEscenarios: &fcutclean&7 = " + state("cutclean")
                    + "&e, &ftimebomb&7 = " + state("timebomb") + "&e. Uso: /uhc scenario <nombre> [on|off]");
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
        plugin.broadcast("&eEscenario &f" + name + "&e: " + (value ? "&aACTIVADO" : "&cDESACTIVADO"));
    }

    private String state(String name) {
        return plugin.getConfig().getBoolean("scenarios." + name, false) ? "&aON" : "&cOFF";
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
        if (args.length == 3 && args[0].equalsIgnoreCase("scenario")) {
            return filter(List.of("on", "off"), args[2]);
        }
        return List.of();
    }
}
