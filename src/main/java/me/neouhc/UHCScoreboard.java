package me.neouhc;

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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Scoreboard lateral por jugador. Los textos y lineas se editan en los archivos de idioma. */
public final class UHCScoreboard {

    private static final int MAX_LINES = 15;

    /** Colores configurables (config.yml > scoreboard.colors): token -> {clave, valor por defecto}. */
    private static final Map<String, String[]> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("%c_label%", new String[]{"label", "&e"});
        COLORS.put("%c_value%", new String[]{"value", "&f"});
        COLORS.put("%c_team%", new String[]{"team", "&b"});
        COLORS.put("%c_on%", new String[]{"active", "&a"});
        COLORS.put("%c_off%", new String[]{"inactive", "&c"});
        COLORS.put("%c_member_on%", new String[]{"member-online", "&a"});
        COLORS.put("%c_member_off%", new String[]{"member-offline", "&8"});
        COLORS.put("%c_muted%", new String[]{"muted", "&7"});
    }

    private final NeoUHC plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;

    public UHCScoreboard(NeoUHC plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 1L, 10L);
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
        obj.setDisplayName(NeoUHC.color(plugin.getConfig().getString("scoreboard.title", "&6&lUHC")));
        syncNametags(sb);
        syncHearts(sb);
        updateTabName(p);

        List<String> lines = buildLines(p);
        for (int i = 0; i < MAX_LINES; i++) {
            Team t = sb.getTeam("line" + i);
            if (t == null) {
                continue;
            }
            if (i < lines.size()) {
                String text = NeoUHC.color(lines.get(i));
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
        // Si config.yml define sus propias lineas se usan esas; si no, las del archivo de idioma.
        List<String> template = plugin.getConfig().getStringList("scoreboard.lines");
        if (template.isEmpty()) {
            template = plugin.lang().list("scoreboard.lines");
        }

        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        String teamName = team == null ? plugin.tr("scoreboard.no-team")
                : plugin.teams().colorOf(team) + team.name();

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
        List<String> colored = new ArrayList<>();
        for (String line : out) {
            colored.add(applyColors(line));
        }
        return colored;
    }

    /** Corazones de vida debajo del nombre de cada jugador. */
    private void syncHearts(Scoreboard sb) {
        Objective hp = sb.getObjective("uhc_hp");
        boolean wanted = plugin.getConfig().getBoolean("tab.hearts-below-name", true);
        if (wanted && hp == null) {
            hp = sb.registerNewObjective("uhc_hp", Criteria.HEALTH, NeoUHC.color("&c\u2764"));
            hp.setDisplaySlot(DisplaySlot.BELOW_NAME);
        } else if (!wanted && hp != null) {
            hp.unregister();
        }
    }

    /** Nombre en el tabulador: [equipo] Nick 20 corazon (la vida es la misma cifra que se ve bajo el nombre). */
    private void updateTabName(Player p) {
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) {
            p.setPlayerListName(null);
            return;
        }
        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        String prefix = "";
        if (team != null && plugin.getConfig().getBoolean("nametag.enabled", true)) {
            prefix = plugin.tr("nametag.prefix", "team", team.name(), "color", plugin.teams().colorOf(team));
        }
        int health = (int) Math.ceil(p.getHealth());
        p.setPlayerListName(NeoUHC.color(plugin.tr("tab.format", "prefix", prefix,
                "player", p.getName(), "hearts", String.valueOf(health))));
    }

    private String applyColors(String text) {
        String result = text;
        for (Map.Entry<String, String[]> e : COLORS.entrySet()) {
            String value = plugin.getConfig().getString("scoreboard.colors." + e.getValue()[0], e.getValue()[1]);
            result = result.replace(e.getKey(), value);
        }
        return result;
    }

    /**
     * Muestra el equipo encima de la cabeza y en el tabulador, usando equipos del scoreboard
     * de cada jugador (cada uno ve los equipos de todos).
     */
    private void syncNametags(Scoreboard sb) {
        Map<String, Team> stale = new HashMap<>();
        for (Team t : sb.getTeams()) {
            if (t.getName().startsWith("ut")) {
                stale.put(t.getName(), t);
            }
        }
        if (plugin.getConfig().getBoolean("nametag.enabled", true)) {
            for (TeamManager.UHCTeam ut : plugin.teams().all()) {
                String key = "ut" + Integer.toHexString(ut.name().toLowerCase().hashCode());
                Team bt = sb.getTeam(key);
                if (bt == null) {
                    bt = sb.registerNewTeam(key);
                }
                stale.remove(key);
                bt.setPrefix(NeoUHC.color(plugin.tr("nametag.prefix", "team", ut.name(),
                        "color", plugin.teams().colorOf(ut))));
                Set<String> wanted = new HashSet<>();
                for (UUID id : ut.members()) {
                    Player member = Bukkit.getPlayer(id);
                    if (member != null) {
                        wanted.add(member.getName());
                    }
                }
                for (String entry : new ArrayList<>(bt.getEntries())) {
                    if (!wanted.contains(entry)) {
                        bt.removeEntry(entry);
                    }
                }
                for (String name : wanted) {
                    if (!bt.hasEntry(name)) {
                        bt.addEntry(name);
                    }
                }
            }
        }
        for (Team t : stale.values()) {
            t.unregister();
        }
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
