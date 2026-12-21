package me.uhccore;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Maneja /team (alias /t) y /tc (alias /teamchat). */
public final class TeamCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("create", "invite", "accept", "leave", "list", "chat");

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
        if (cmd.getName().equalsIgnoreCase("tc")) {
            chat(p, args, 0);
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        TeamManager tm = plugin.teams();
        String error;
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 2) {
                    plugin.send(p, "&cUso: /team create <nombre>");
                    return true;
                }
                error = tm.create(p, args[1]);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&aEquipo &f" + args[1] + " &acreado. Invita con /team invite <jugador>.");
            }
            case "invite" -> {
                if (args.length < 2) {
                    plugin.send(p, "&cUso: /team invite <jugador>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.send(p, "&cEse jugador no está conectado.");
                    return true;
                }
                error = tm.invite(p, target);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                TeamManager.UHCTeam team = tm.getTeam(p.getUniqueId());
                plugin.send(p, "&aInvitación enviada a &f" + target.getName() + "&a.");
                sendInvitation(target, p, team.name());
            }
            case "accept" -> {
                error = tm.accept(p, args.length >= 2 ? args[1] : null);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&aTe uniste al equipo &f" + tm.getTeam(p.getUniqueId()).name() + "&a.");
            }
            case "leave" -> {
                error = tm.leave(p);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.send(p, "&eSaliste de tu equipo.");
            }
            case "list" -> list(p);
            case "chat" -> chat(p, args, 1);
            default -> help(p);
        }
        plugin.scoreboard().updateAll();
        return true;
    }

    /** Mensaje con boton clicable para aceptar. */
    private void sendInvitation(Player target, Player inviter, String teamName) {
        TextComponent line = new TextComponent(TextComponent.fromLegacyText(UHCPlugin.color(
                "&6[UHC] &e" + inviter.getName() + " te invitó al equipo &f" + teamName + "&e. ")));
        TextComponent button = new TextComponent(TextComponent.fromLegacyText(UHCPlugin.color("&a&l[ACEPTAR]")));
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/team accept " + teamName));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new Text("Haz clic para unirte al equipo " + teamName)));
        line.addExtra(button);
        TextComponent tail = new TextComponent(TextComponent.fromLegacyText(UHCPlugin.color(" &7(60 s)")));
        line.addExtra(tail);
        target.spigot().sendMessage(line);
    }

    private void chat(Player p, String[] args, int from) {
        TeamManager tm = plugin.teams();
        if (tm.getTeam(p.getUniqueId()) == null) {
            plugin.send(p, "&cNo estás en ningún equipo.");
            return;
        }
        if (args.length <= from) {
            boolean on = tm.toggleChat(p.getUniqueId());
            plugin.send(p, on
                    ? "&aChat de equipo ACTIVADO: lo que escribas solo lo verá tu equipo. Usa /tc para salir."
                    : "&eChat de equipo desactivado.");
            return;
        }
        String message = String.join(" ", Arrays.copyOfRange(args, from, args.length));
        tm.sendTeamChat(p, message);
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
        plugin.send(p, "&eComandos de equipo:");
        p.sendMessage(UHCPlugin.color("&f/team create <nombre> &7- Crea un equipo"));
        p.sendMessage(UHCPlugin.color("&f/team invite <jugador> &7- Invita a un jugador (clic para aceptar)"));
        p.sendMessage(UHCPlugin.color("&f/team accept &7- Acepta la invitación"));
        p.sendMessage(UHCPlugin.color("&f/team leave &7- Sales de tu equipo"));
        p.sendMessage(UHCPlugin.color("&f/team list &7- Lista de equipos"));
        p.sendMessage(UHCPlugin.color("&f/tc [mensaje] &7- Chat de equipo (sin mensaje: activar/desactivar)"));
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) {
                out.add(o);
            }
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (cmd.getName().equalsIgnoreCase("tc")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("invite")) {
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (plugin.teams().getTeam(online.getUniqueId()) == null) {
                    names.add(online.getName());
                }
            }
            return filter(names, args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("accept") && sender instanceof Player p) {
            String pending = plugin.teams().pendingInviteTeam(p.getUniqueId());
            return pending == null ? List.of() : filter(List.of(pending), args[1]);
        }
        return List.of();
    }
}
