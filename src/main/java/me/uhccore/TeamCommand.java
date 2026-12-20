package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class TeamCommand implements TabExecutor {

    private final UHCPlugin plugin;

    public TeamCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.send(sender, "&cSolo los jugadores pueden usar este comando.");
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        TeamManager tm = plugin.teams();
        String error;
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "crear", "create" -> {
                if (args.length < 2) {
                    plugin.send(p, "&cUso: /team crear <nombre>");
                    return true;
                }
                error = tm.create(p, args[1]);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&aEquipo &f" + args[1] + " &acreado. Invita con /team invitar <jugador>.");
            }
            case "invitar", "invite" -> {
                if (args.length < 2) {
                    plugin.send(p, "&cUso: /team invitar <jugador>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.send(p, "&cEse jugador no esta conectado.");
                    return true;
                }
                error = tm.invite(p, target);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                TeamManager.UHCTeam team = tm.getTeam(p.getUniqueId());
                plugin.send(p, "&aInvitacion enviada a &f" + target.getName() + "&a.");
                plugin.send(target, "&e" + p.getName() + " te invito al equipo &f" + team.name()
                        + "&e. Usa &f/team aceptar &e(expira en 60 s).");
            }
            case "aceptar", "accept" -> {
                error = tm.accept(p);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&aTe uniste al equipo &f" + tm.getTeam(p.getUniqueId()).name() + "&a.");
            }
            case "salir", "leave" -> {
                error = tm.leave(p);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&eSaliste de tu equipo.");
            }
            case "lista", "list" -> list(p);
            default -> help(p);
        }
        plugin.scoreboard().updateAll();
        return true;
    }

    private void list(Player p) {
        if (plugin.teams().all().isEmpty()) {
            plugin.send(p, "&7No hay equipos creados.");
            return;
        }
        plugin.send(p, "&eEquipos:");
        for (TeamManager.UHCTeam team : plugin.teams().all()) {
            List<String> names = new ArrayList<>();
            for (UUID id : team.members()) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                names.add(op.getName() != null ? op.getName() : id.toString());
            }
            plugin.send(p, "&b" + team.name() + " &7(" + names.size() + "/" + plugin.teams().maxSize()
                    + "): &f" + String.join(", ", names));
        }
    }

    private void help(Player p) {
        plugin.send(p, "&eComandos: &f/team crear <nombre> | invitar <jugador> | aceptar | salir | lista");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("crear", "invitar", "aceptar", "salir", "lista");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("invitar")) {
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                names.add(online.getName());
            }
            return names;
        }
        return List.of();
    }
}
