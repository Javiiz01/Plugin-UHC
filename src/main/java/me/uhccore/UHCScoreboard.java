package me.uhccore;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Scoreboard lateral por jugador (sin parpadeo, usando prefijos de teams). */
public final class UHCScoreboard {

    private static final int LINES = 9;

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
        Component title = UHCPlugin.color(plugin.getConfig().getString("scoreboard-title", "&6&lUHC"));
        Objective obj = sb.registerNewObjective("uhc", Criteria.DUMMY, title);
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        for (int i = 0; i < LINES; i++) {
            Team t = sb.registerNewTeam("line" + i);
            String entry = entry(i);
            t.addEntry(entry);
            obj.getScore(entry).setScore(LINES - i);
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

        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        String teamName = team == null ? "&7Ninguno" : "&b" + team.name();

        WorldBorder border = p.getWorld().getWorldBorder();
        Location c = border.getCenter();
        double radius = border.getSize() / 2.0;
        Location loc = p.getLocation();
        int dist = (int) Math.max(0, radius - Math.max(
                Math.abs(loc.getX() - c.getX()),
                Math.abs(loc.getZ() - c.getZ())));

        String[] lines = {
                "&7&m                    ",
                "&eKills: &f" + plugin.getKills(p.getUniqueId()),
                "&eEquipo: " + teamName,
                "&ePvP: " + (plugin.isPvp() ? "&aACTIVO" : "&cINACTIVO"),
                "",
                "&eBorde: &f\u00b1" + Math.round(radius),
                "&eCentro: &f" + Math.round(c.getX()) + ", " + Math.round(c.getZ()),
                "&eDist. borde: &f" + dist,
                "&7&m                    "
        };

        for (int i = 0; i < LINES; i++) {
            Team t = sb.getTeam("line" + i);
            if (t != null) {
                t.prefix(lines[i].isEmpty() ? Component.empty() : UHCPlugin.color(lines[i]));
            }
        }
    }
}
