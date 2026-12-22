package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** /leaderboard [kills|kdr] (alias /lb, /top): ranking de la partida actual. */
public final class LeaderboardCommand implements TabExecutor {

    private static final int TOP = 10;

    private final UHCPlugin plugin;

    public LeaderboardCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    private record Row(String name, int kills, int deaths, double kdr) {
    }

    private List<Row> rows() {
        Set<UUID> ids = new HashSet<>(plugin.killsMap().keySet());
        ids.addAll(plugin.deathsMap().keySet());
        List<Row> rows = new ArrayList<>();
        for (UUID id : ids) {
            String name = Bukkit.getOfflinePlayer(id).getName();
            int kills = plugin.getKills(id);
            int deaths = plugin.getDeaths(id);
            rows.add(new Row(name != null ? name : "???", kills, deaths, kills / (double) Math.max(1, deaths)));
        }
        return rows;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String type = args.length >= 1 ? args[0].toLowerCase(Locale.ROOT) : "kills";
        List<Row> rows = rows();
        if (type.equals("kills")) {
            rows.sort((a, b) -> b.kills() != a.kills() ? Integer.compare(b.kills(), a.kills())
                    : Double.compare(b.kdr(), a.kdr()));
        } else if (type.equals("kdr")) {
            rows.sort((a, b) -> Double.compare(b.kdr(), a.kdr()) != 0 ? Double.compare(b.kdr(), a.kdr())
                    : Integer.compare(b.kills(), a.kills()));
        } else {
            plugin.msg(sender, "leaderboard.usage");
            return true;
        }
        sender.sendMessage(UHCPlugin.color(plugin.tr(type.equals("kills")
                ? "leaderboard.kills-title" : "leaderboard.kdr-title")));
        if (rows.isEmpty()) {
            sender.sendMessage(UHCPlugin.color(plugin.tr("leaderboard.empty")));
            return true;
        }
        int pos = 1;
        for (Row r : rows) {
            if (pos > TOP) {
                break;
            }
            sender.sendMessage(UHCPlugin.color(plugin.tr("leaderboard.entry",
                    "pos", String.valueOf(pos), "player", r.name(),
                    "kills", String.valueOf(r.kills()), "deaths", String.valueOf(r.deaths()),
                    "kdr", String.format(Locale.US, "%.2f", r.kdr()))));
            pos++;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            for (String o : List.of("kills", "kdr")) {
                if (o.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(o);
                }
            }
            return out;
        }
        return List.of();
    }
}
