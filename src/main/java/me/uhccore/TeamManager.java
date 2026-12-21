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
import java.util.concurrent.ConcurrentHashMap;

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
    // Se consulta desde el hilo asincrono del chat, por eso es concurrente.
    private final Set<UUID> chatMode = ConcurrentHashMap.newKeySet();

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

    /** Nombre del equipo que invito a este jugador (invitacion vigente), o null. */
    public String pendingInviteTeam(UUID id) {
        Invite inv = invites.get(id);
        if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
            return null;
        }
        UHCTeam team = teams.get(inv.teamKey());
        return team == null ? null : team.name();
    }

    // Cada metodo devuelve null si todo salio bien, o un mensaje de error.

    public String create(Player p, String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return "&cEl nombre solo puede tener letras, números y _ (máximo 16).";
        }
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "&cYa estás en un equipo. Usa /team leave primero.";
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
            return "&cNo estás en ningún equipo.";
        }
        if (!team.leader().equals(leader.getUniqueId())) {
            return "&cSolo el líder del equipo puede invitar.";
        }
        if (target.equals(leader)) {
            return "&cNo puedes invitarte a ti mismo.";
        }
        if (byPlayer.containsKey(target.getUniqueId())) {
            return "&c" + target.getName() + " ya está en un equipo.";
        }
        if (team.members().size() >= maxSize()) {
            return "&cTu equipo está lleno (máximo " + maxSize() + ").";
        }
        invites.put(target.getUniqueId(),
                new Invite(team.name().toLowerCase(), System.currentTimeMillis() + INVITE_MILLIS));
        return null;
    }

    /** wanted = nombre del equipo (opcional). Si es null se acepta la invitacion pendiente. */
    public String accept(Player p, String wanted) {
        Invite inv = invites.get(p.getUniqueId());
        if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
            invites.remove(p.getUniqueId());
            return "&cNo tienes invitaciones pendientes (duran 60 segundos).";
        }
        if (wanted != null && !wanted.equalsIgnoreCase(inv.teamKey())) {
            return "&cEsa invitación no es de ese equipo.";
        }
        invites.remove(p.getUniqueId());
        if (byPlayer.containsKey(p.getUniqueId())) {
            return "&cYa estás en un equipo.";
        }
        UHCTeam team = teams.get(inv.teamKey());
        if (team == null) {
            return "&cEse equipo ya no existe.";
        }
        if (team.members().size() >= maxSize()) {
            return "&cEse equipo ya está lleno.";
        }
        team.members().add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), team);
        broadcast(team, "&a" + p.getName() + " se unió al equipo &f" + team.name() + "&a.");
        return null;
    }

    public String leave(Player p) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            return "&cNo estás en ningún equipo.";
        }
        chatMode.remove(p.getUniqueId());
        removeMember(team, p.getUniqueId());
        if (teams.containsKey(team.name().toLowerCase())) {
            broadcast(team, "&e" + p.getName() + " salió del equipo.");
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

    // ---------------------------------------------------------------- chat de equipo

    /** Activa/desactiva el modo chat de equipo. Devuelve el nuevo estado. */
    public boolean toggleChat(UUID id) {
        if (chatMode.remove(id)) {
            return false;
        }
        chatMode.add(id);
        return true;
    }

    public boolean inChatMode(UUID id) {
        return chatMode.contains(id);
    }

    public void sendTeamChat(Player p, String message) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            chatMode.remove(p.getUniqueId());
            plugin.send(p, "&cNo estás en ningún equipo.");
            return;
        }
        String format = plugin.getConfig().getString("team-chat-format",
                "&b[Equipo] &f%player%&7: &f%message%");
        // Primero se colorea el formato y luego se inserta el mensaje, para que
        // los jugadores no puedan usar codigos de color en el chat.
        String line = UHCPlugin.color(format.replace("%player%", p.getName())).replace("%message%", message);
        for (UUID id : team.members()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                member.sendMessage(line);
            }
        }
    }

    public void clear() {
        teams.clear();
        byPlayer.clear();
        invites.clear();
        chatMode.clear();
    }
}
