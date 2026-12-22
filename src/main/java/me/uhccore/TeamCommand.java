package me.uhccore;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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

    private static final List<String> SUBCOMMANDS =
            List.of("create", "invite", "accept", "leave", "list", "info", "i", "rename", "kick", "color", "chat");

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
        if (cmd.getName().equalsIgnoreCase("tl")) {
            teamLocations(p);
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
            case "info", "i" -> {
                TeamManager.UHCTeam team;
                if (args.length >= 2) {
                    team = tm.find(args[1]);
                    if (team == null) {
                        plugin.msg(p, "team.info-not-found", "team", args[1]);
                        return true;
                    }
                } else if (args[0].equalsIgnoreCase("i")) {
                    // /t i : tu propio equipo, al instante
                    team = tm.getTeam(p.getUniqueId());
                    if (team == null) {
                        plugin.msg(p, "team.not-in-team");
                        return true;
                    }
                } else {
                    // /team info : lista de equipos con clic para ver los miembros
                    infoList(p);
                    return true;
                }
                info(p, team);
                return true;
            }
            case "rename" -> {
                if (args.length < 2) {
                    plugin.msg(p, "team.rename-usage");
                    return true;
                }
                error = tm.rename(p, args[1]);
                if (error != null) {
                    plugin.send(p, error);
                }
            }
            case "kick" -> {
                if (args.length < 2) {
                    plugin.msg(p, "team.kick-usage");
                    return true;
                }
                error = tm.kick(p, args[1]);
                if (error != null) {
                    plugin.send(p, error);
                }
            }
            case "color" -> {
                ColorMenu.open(plugin, p);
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
            plugin.msg(p, "team.list-entry", "team", team.name(), "color", plugin.teams().colorOf(team),
                    "count", String.valueOf(team.members().size()),
                    "max", String.valueOf(plugin.teams().maxSize()));
        }
        plugin.msg(p, "team.list-hint");
    }

    /** /team info <equipo>: lider y miembros (conectados en verde). */
    private void info(Player p, TeamManager.UHCTeam team) {
        OfflinePlayer leader = Bukkit.getOfflinePlayer(team.leader());
        p.sendMessage(UHCPlugin.color(plugin.tr("team.info-header", "team", team.name(),
                "color", plugin.teams().colorOf(team))));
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

    /** /team info : cada equipo es clicable (clic izquierdo = ver miembros) y al pasar el raton muestra sus miembros. */
    private void infoList(Player p) {
        if (plugin.teams().all().isEmpty()) {
            plugin.msg(p, "team.list-none");
            return;
        }
        plugin.msg(p, "team.info-list-header");
        for (TeamManager.UHCTeam team : plugin.teams().all()) {
            String label = " " + plugin.teams().colorOf(team) + team.name() + " &7(" + team.members().size()
                    + "/" + plugin.teams().maxSize() + ")";
            TextComponent line = new TextComponent(TextComponent.fromLegacyText(UHCPlugin.color(label)));
            line.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/team info " + team.name()));
            StringBuilder hover = new StringBuilder(plugin.tr("team.info-hover-title"));
            for (UUID id : team.members()) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                String name = op.getName() != null ? op.getName() : "???";
                hover.append('\n').append(plugin.tr(op.isOnline() ? "team.info-member-online" : "team.info-member-offline",
                        "player", name, "tag", id.equals(team.leader()) ? plugin.tr("team.info-leader-tag") : ""));
            }
            line.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    new Text(TextComponent.fromLegacyText(UHCPlugin.color(hover.toString())))));
            p.spigot().sendMessage(line);
        }
    }

    /** /tl : coordenadas de tus companeros de equipo. */
    private void teamLocations(Player p) {
        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        if (team == null) {
            plugin.msg(p, "team.not-in-team");
            return;
        }
        boolean any = false;
        plugin.msg(p, "team.tl-header");
        for (UUID id : team.members()) {
            if (id.equals(p.getUniqueId())) {
                continue;
            }
            any = true;
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            String name = op.getName() != null ? op.getName() : "???";
            Player member = Bukkit.getPlayer(id);
            if (member == null) {
                plugin.msg(p, "team.tl-offline", "player", name);
                continue;
            }
            Location l = member.getLocation();
            boolean sameWorld = l.getWorld() != null && l.getWorld().equals(p.getWorld());
            plugin.msg(p, "team.tl-entry", "player", name,
                    "x", String.valueOf(l.getBlockX()), "y", String.valueOf(l.getBlockY()),
                    "z", String.valueOf(l.getBlockZ()),
                    "world", l.getWorld() != null ? l.getWorld().getName() : "?",
                    "distance", sameWorld ? String.valueOf((int) l.distance(p.getLocation())) : "?");
        }
        if (!any) {
            plugin.msg(p, "team.tl-alone");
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
        if (cmd.getName().equalsIgnoreCase("tc") || cmd.getName().equalsIgnoreCase("tl")) {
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
        if (args.length == 2 && args[0].equalsIgnoreCase("kick") && sender instanceof Player kp) {
            TeamManager.UHCTeam mine = plugin.teams().getTeam(kp.getUniqueId());
            List<String> names = new ArrayList<>();
            if (mine != null) {
                for (UUID id : mine.members()) {
                    String n = Bukkit.getOfflinePlayer(id).getName();
                    if (n != null && !id.equals(kp.getUniqueId())) {
                        names.add(n);
                    }
                }
            }
            return filter(names, args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("i"))) {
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
