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

    private static final List<String> SUBCOMMANDS = List.of("create", "invite", "accept", "leave", "list", "info", "chat");

    private final UHCPlugin plugin;

    public TeamCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.msg(sender, "general.players-only");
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
                    plugin.msg(p, "team.usage-create");
                    return true;
                }
                error = tm.create(p, args[1]);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.msg(p, "team.created", "team", args[1]);
            }
            case "invite" -> {
                if (args.length < 2) {
                    plugin.msg(p, "team.usage-invite");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.msg(p, "team.not-online");
                    return true;
                }
                error = tm.invite(p, target);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                TeamManager.UHCTeam team = tm.getTeam(p.getUniqueId());
                plugin.msg(p, "team.invite-sent", "player", target.getName());
                sendInvitation(target, p, team.name());
            }
            case "accept" -> {
                error = tm.accept(p, args.length >= 2 ? args[1] : null);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.msg(p, "team.joined", "team", tm.getTeam(p.getUniqueId()).name());
            }
            case "leave" -> {
                error = tm.leave(p);
                if (error != null) {
                    plugin.send(p, error);
                    return true;
                }
                plugin.msg(p, "team.left");
            }
            case "list" -> list(p);
            case "info" -> {
                TeamManager.UHCTeam team;
                if (args.length >= 2) {
                    team = tm.find(args[1]);
                    if (team == null) {
                        plugin.msg(p, "team.info-not-found", "team", args[1]);
                        return true;
                    }
                } else {
                    team = tm.getTeam(p.getUniqueId());
                    if (team == null) {
                        plugin.msg(p, "team.not-in-team");
                        return true;
                    }
                }
                info(p, team);
                return true;
            }
            case "chat" -> chat(p, args, 1);
            default -> help(p);
        }
        plugin.scoreboard().updateAll();
        return true;
    }

    /** Mensaje con boton clicable para aceptar. */
    private void sendInvitation(Player target, Player inviter, String teamName) {
        String text = plugin.tr("prefix") + plugin.tr("team.invite-received",
                "player", inviter.getName(), "team", teamName);
        TextComponent line = new TextComponent(TextComponent.fromLegacyText(UHCPlugin.color(text)));
        TextComponent button = new TextComponent(TextComponent.fromLegacyText(
                UHCPlugin.color(plugin.tr("team.invite-button"))));
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/team accept " + teamName));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new Text(plugin.tr("team.invite-hover", "team", teamName))));
        line.addExtra(button);
        line.addExtra(new TextComponent(TextComponent.fromLegacyText(
                UHCPlugin.color(plugin.tr("team.invite-expires")))));
        target.spigot().sendMessage(line);
    }

    private void chat(Player p, String[] args, int from) {
        TeamManager tm = plugin.teams();
        if (tm.getTeam(p.getUniqueId()) == null) {
            plugin.msg(p, "team.not-in-team");
            return;
        }
        if (args.length <= from) {
            boolean on = tm.toggleChat(p.getUniqueId());
            plugin.msg(p, on ? "team.chat-on" : "team.chat-off");
            return;
        }
        String message = String.join(" ", Arrays.copyOfRange(args, from, args.length));
        tm.sendTeamChat(p, message);
    }

    private void list(Player p) {
        if (plugin.teams().all().isEmpty()) {
            plugin.msg(p, "team.list-none");
            return;
        }
        plugin.msg(p, "team.list-header");
        for (TeamManager.UHCTeam team : plugin.teams().all()) {
            plugin.msg(p, "team.list-entry", "team", team.name(),
                    "count", String.valueOf(team.members().size()),
                    "max", String.valueOf(plugin.teams().maxSize()));
        }
        plugin.msg(p, "team.list-hint");
    }

    /** /team info <equipo>: lider y miembros (conectados en verde). */
    private void info(Player p, TeamManager.UHCTeam team) {
        OfflinePlayer leader = Bukkit.getOfflinePlayer(team.leader());
        p.sendMessage(UHCPlugin.color(plugin.tr("team.info-header", "team", team.name())));
        plugin.msg(p, "team.info-leader", "player", leader.getName() != null ? leader.getName() : "???");
        plugin.msg(p, "team.info-members", "count", String.valueOf(team.members().size()),
                "max", String.valueOf(plugin.teams().maxSize()));
        for (UUID id : team.members()) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            String name = op.getName() != null ? op.getName() : "???";
            String tag = id.equals(team.leader()) ? plugin.tr("team.info-leader-tag") : "";
            p.sendMessage(UHCPlugin.color(plugin.tr(op.isOnline() ? "team.info-member-online" : "team.info-member-offline",
                    "player", name, "tag", tag)));
        }
    }

    private void help(Player p) {
        for (String line : plugin.lang().list("team.help")) {
            p.sendMessage(UHCPlugin.color(line));
        }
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
        if (args.length == 2 && args[0].equalsIgnoreCase("info")) {
            List<String> names = new ArrayList<>();
            for (TeamManager.UHCTeam team : plugin.teams().all()) {
                names.add(team.name());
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
