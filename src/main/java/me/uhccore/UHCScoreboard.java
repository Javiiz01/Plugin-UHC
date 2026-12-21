package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Scoreboard lateral por jugador. Los textos y lineas se editan en los archivos de idioma. */
public final class UHCScoreboard {

    private static final int MAX_LINES = 15;

    private final UHCPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;

    public UHCScoreboard(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 1L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            remove(p);
        }
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    public void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            update(p);
        }
    }

    private Scoreboard create() {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = sb.registerNewObjective("uhc", Criteria.DUMMY, "UHC");
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        for (int i = 0; i < MAX_LINES; i++) {
            Team t = sb.registerNewTeam("line" + i);
            t.addEntry(entry(i));
        }
        return sb;
    }

    private static String entry(int i) {
        return "\u00a7" + Integer.toHexString(i);
    }

    public void update(Player p) {
        Scoreboard sb = boards.computeIfAbsent(p.getUniqueId(), id -> create());
        if (p.getScoreboard() != sb) {
            p.setScoreboard(sb);
        }
        Objective obj = sb.getObjective("uhc");
        if (obj == null) {
            return;
        }
        obj.setDisplayName(UHCPlugin.color(plugin.tr("scoreboard.title")));

        List<String> lines = buildLines(p);
        for (int i = 0; i < MAX_LINES; i++) {
            Team t = sb.getTeam("line" + i);
            if (t == null) {
                continue;
            }
            if (i < lines.size()) {
                String text = UHCPlugin.color(lines.get(i));
                if (text.length() > 64) {
                    text = text.substring(0, 64);
                }
                t.setPrefix(text);
                obj.getScore(entry(i)).setScore(lines.size() - i);
            } else {
                sb.resetScores(entry(i));
            }
        }
    }

    private List<String> buildLines(Player p) {
        List<String> template = plugin.lang().list("scoreboard.lines");

        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        String teamName = team == null ? plugin.tr("scoreboard.no-team") : team.name();

        String pvpText;
        if (plugin.isPvp()) {
            pvpText = plugin.tr("scoreboard.pvp-on");
        } else if (plugin.game().pvpCountdownActive()) {
            pvpText = plugin.tr("scoreboard.pvp-off-timer", "time", plugin.game().pvpRemainingText());
        } else {
            pvpText = plugin.tr("scoreboard.pvp-off");
        }

        WorldBorder border = p.getWorld().getWorldBorder();
        Location c = border.getCenter();
        double radius = border.getSize() / 2.0;
        Location loc = p.getLocation();
        long dist = (long) Math.max(0, radius - Math.max(
                Math.abs(loc.getX() - c.getX()),
                Math.abs(loc.getZ() - c.getZ())));

        Map<String, String> vars = new HashMap<>();
        vars.put("%player%", p.getName());
        vars.put("%kills%", String.valueOf(plugin.getKills(p.getUniqueId())));
        vars.put("%team%", teamName);
        vars.put("%pvp%", pvpText);
        vars.put("%border_radius%", String.valueOf(Math.round(radius)));
        vars.put("%border_min_x%", String.valueOf(Math.round(c.getX() - radius)));
        vars.put("%border_max_x%", String.valueOf(Math.round(c.getX() + radius)));
        vars.put("%border_min_z%", String.valueOf(Math.round(c.getZ() - radius)));
        vars.put("%border_max_z%", String.valueOf(Math.round(c.getZ() + radius)));
        vars.put("%border_center_x%", String.valueOf(Math.round(c.getX())));
        vars.put("%border_center_z%", String.valueOf(Math.round(c.getZ())));
        vars.put("%border_distance%", String.valueOf(dist));
        vars.put("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()));
        vars.put("%time%", plugin.game().timeText());
        vars.put("%pvp_timer%", plugin.game().pvpTimerText());
        vars.put("%border_timer%", plugin.game().borderTimerText());
        vars.put("%alive%", String.valueOf(plugin.game().aliveCount()));
        vars.put("%alive_teams%", String.valueOf(plugin.game().aliveTeamCount()));

        List<String> out = new ArrayList<>();
        for (String raw : template) {
            if (raw.trim().equals("%team_members%")) {
                out.addAll(memberLines(p, team));
                continue;
            }
            String line = raw;
            for (Map.Entry<String, String> e : vars.entrySet()) {
                line = line.replace(e.getKey(), e.getValue());
            }
            out.add(line);
        }
        if (out.size() > MAX_LINES) {
            out = new ArrayList<>(out.subList(0, MAX_LINES));
        }
        return out;
    }

    private List<String> memberLines(Player viewer, TeamManager.UHCTeam team) {
        List<String> result = new ArrayList<>();
        if (team != null) {
            for (UUID id : team.members()) {
                if (id.equals(viewer.getUniqueId())) {
                    continue;
                }
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                String name = op.getName() != null ? op.getName() : "???";
                String format = op.isOnline()
                        ? plugin.tr("scoreboard.member-online")
                        : plugin.tr("scoreboard.member-offline");
                result.add(format.replace("%player%", name));
            }
        }
        if (result.isEmpty()) {
            result.add(plugin.tr("scoreboard.no-members"));
        }
        return result;
    }
}
