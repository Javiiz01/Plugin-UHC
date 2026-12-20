package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TeamManager {

    public static final class UHCTeam {
        private final String name;
        private UUID leader;
        private final Set<UUID> members = new LinkedHashSet<>();

        private UHCTeam(String name, UUID leader) {
            this.name = name;
            this.leader = leader;
            this.members.add(leader);
        }

        public String name() {
            return name;
        }

        public UUID leader() {
            return leader;
        }

        public Set<UUID> members() {
            return members;
        }
    }

    private record Invite(String teamKey, long expiresAt) {
    }

    private static final long INVITE_MILLIS = 60_000L;

    private final UHCPlugin plugin;
    private final Map<String, UHCTeam> teams = new LinkedHashMap<>();
    private final Map<UUID, UHCTeam> byPlayer = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();

    public TeamManager(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    public UHCTeam getTeam(UUID id) {
        return byPlayer.get(id);
    }

    public boolean sameTeam(UUID a, UUID b) {
        UHCTeam t = byPlayer.get(a);
        return t != null && t == byPlayer.get(b);
    }

    public Collection<UHCTeam> all() {
        return teams.values();
    }

    public int maxSize() {
        return Math.max(1, plugin.getConfig().getInt("max-team-size", 3));
    }

    /** Cada metodo devuelve null si todo salio bien, o un mensaje de error. */

    public String create(Player p, String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return "&cEl nombre solo puede tener letras, numeros y _ (maximo 16).";
        }
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "&cYa estas en un equipo. Usa /team salir primero.";
        }
        String key = name.toLowerCase();
        if (teams.containsKey(key)) {
            return "&cYa existe un equipo con ese nombre.";
        }
        UHCTeam team = new UHCTeam(name, p.getUniqueId());
        teams.put(key, team);
        byPlayer.put(p.getUniqueId(), team);
        return null;
    }

    public String invite(Player leader, Player target) {
        UHCTeam team = byPlayer.get(leader.getUniqueId());
        if (team == null) {
            return "&cNo estas en ningun equipo.";
        }
        if (!team.leader().equals(leader.getUniqueId())) {
            return "&cSolo el lider del equipo puede invitar.";
        }
        if (target.equals(leader)) {
            return "&cNo puedes invitarte a ti mismo.";
        }
        if (byPlayer.containsKey(target.getUniqueId())) {
            return "&c" + target.getName() + " ya esta en un equipo.";
        }
        if (team.members().size() >= maxSize()) {
            return "&cTu equipo esta lleno (maximo " + maxSize() + ").";
        }
        invites.put(target.getUniqueId(),
                new Invite(team.name().toLowerCase(), System.currentTimeMillis() + INVITE_MILLIS));
        return null;
    }

    public String accept(Player p) {
        Invite inv = invites.remove(p.getUniqueId());
        if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
            return "&cNo tienes invitaciones pendientes (duran 60 segundos).";
        }
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "&cYa estas en un equipo.";
        }
        UHCTeam team = teams.get(inv.teamKey());
        if (team == null) {
            return "&cEse equipo ya no existe.";
        }
        if (team.members().size() >= maxSize()) {
            return "&cEse equipo ya esta lleno.";
        }
        team.members().add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), team);
        broadcast(team, "&a" + p.getName() + " se unio al equipo &f" + team.name() + "&a.");
        return null;
    }

    public String leave(Player p) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            return "&cNo estas en ningun equipo.";
        }
        removeMember(team, p.getUniqueId());
        if (teams.containsKey(team.name().toLowerCase())) {
            broadcast(team, "&e" + p.getName() + " salio del equipo.");
        }
        return null;
    }

    private void removeMember(UHCTeam team, UUID id) {
        team.members().remove(id);
        byPlayer.remove(id);
        if (team.members().isEmpty()) {
            teams.remove(team.name().toLowerCase());
        } else if (team.leader().equals(id)) {
            team.leader = team.members().iterator().next();
        }
    }

    public void broadcast(UHCTeam team, String message) {
        for (UUID id : team.members()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                plugin.send(member, message);
            }
        }
    }

    public void clear() {
        teams.clear();
        byPlayer.clear();
        invites.clear();
    }
}
