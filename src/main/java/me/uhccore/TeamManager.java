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
        private String name;
        private char color = 'b';
        private long lastRename;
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

        /** Codigo de color (0-9, a-f) del equipo. */
        public char color() {
            return color;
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
    private final Map<UUID, UHCTeam> byPlayer = new ConcurrentHashMap<>();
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

    /** Busca un equipo por nombre (sin distinguir mayusculas), o null. */
    public UHCTeam find(String name) {
        return teams.get(name.toLowerCase());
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

    /** Color del equipo como codigo & (por ejemplo "&b"). */
    public String colorOf(UHCTeam team) {
        return "&" + team.color();
    }

    // Cada metodo devuelve null si todo salio bien, o un mensaje de error.

    public String rename(Player p, String newName) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            return plugin.tr("team.not-in-team");
        }
        if (!team.leader().equals(p.getUniqueId())) {
            return plugin.tr("team.leader-only");
        }
        if (!newName.matches("[A-Za-z0-9_]{1,16}")) {
            return plugin.tr("team.invalid-name");
        }
        String oldKey = team.name().toLowerCase();
        String newKey = newName.toLowerCase();
        if (!newKey.equals(oldKey) && teams.containsKey(newKey)) {
            return plugin.tr("team.name-taken");
        }
        long cooldown = Math.max(0, plugin.getConfig().getLong("team.rename-cooldown-seconds", 30)) * 1000L;
        long left = team.lastRename + cooldown - System.currentTimeMillis();
        if (team.lastRename > 0 && left > 0) {
            return plugin.tr("team.rename-cooldown", "seconds", String.valueOf((long) Math.ceil(left / 1000.0)));
        }
        String oldName = team.name();
        teams.remove(oldKey);
        team.name = newName;
        team.lastRename = System.currentTimeMillis();
        teams.put(newKey, team);
        invites.replaceAll((id, inv) -> inv.teamKey().equals(oldKey) ? new Invite(newKey, inv.expiresAt()) : inv);
        broadcast(team, plugin.tr("team.rename-done", "player", p.getName(), "old", oldName, "team", newName));
        return null;
    }

    public String kick(Player leader, String targetName) {
        UHCTeam team = byPlayer.get(leader.getUniqueId());
        if (team == null) {
            return plugin.tr("team.not-in-team");
        }
        if (!team.leader().equals(leader.getUniqueId())) {
            return plugin.tr("team.leader-only");
        }
        UUID targetId = null;
        for (UUID id : team.members()) {
            String n = Bukkit.getOfflinePlayer(id).getName();
            if (n != null && n.equalsIgnoreCase(targetName)) {
                targetId = id;
                break;
            }
        }
        if (targetId == null) {
            return plugin.tr("team.kick-not-member", "player", targetName);
        }
        if (targetId.equals(leader.getUniqueId())) {
            return plugin.tr("team.kick-self");
        }
        String name = Bukkit.getOfflinePlayer(targetId).getName();
        chatMode.remove(targetId);
        removeMember(team, targetId);
        broadcast(team, plugin.tr("team.kick-broadcast", "player", name != null ? name : targetName));
        Player target = Bukkit.getPlayer(targetId);
        if (target != null) {
            plugin.msg(target, "team.kicked", "team", team.name());
        }
        return null;
    }

    public String setColor(Player p, char code) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            return plugin.tr("team.not-in-team");
        }
        if (!team.leader().equals(p.getUniqueId())) {
            return plugin.tr("team.leader-only");
        }
        team.color = code;
        return null;
    }

    public String create(Player p, String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return plugin.tr("team.invalid-name");
        }
        if (byPlayer.containsKey(p.getUniqueId())) {
            return plugin.tr("team.already-in-team");
        }
        String key = name.toLowerCase();
        if (teams.containsKey(key)) {
            return plugin.tr("team.name-taken");
        }
        UHCTeam team = new UHCTeam(name, p.getUniqueId());
        teams.put(key, team);
        byPlayer.put(p.getUniqueId(), team);
        return null;
    }

    public String invite(Player leader, Player target) {
        UHCTeam team = byPlayer.get(leader.getUniqueId());
        if (team == null) {
            return plugin.tr("team.not-in-team");
        }
        if (!team.leader().equals(leader.getUniqueId())) {
            return plugin.tr("team.not-leader");
        }
        if (target.equals(leader)) {
            return plugin.tr("team.cannot-invite-self");
        }
        if (byPlayer.containsKey(target.getUniqueId())) {
            return plugin.tr("team.target-in-team", "player", target.getName());
        }
        if (team.members().size() >= maxSize()) {
            return plugin.tr("team.team-full", "max", String.valueOf(maxSize()));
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
            return plugin.tr("team.no-invites");
        }
        if (wanted != null && !wanted.equalsIgnoreCase(inv.teamKey())) {
            return plugin.tr("team.wrong-invite");
        }
        invites.remove(p.getUniqueId());
        if (byPlayer.containsKey(p.getUniqueId())) {
            return plugin.tr("team.already-in-team");
        }
        UHCTeam team = teams.get(inv.teamKey());
        if (team == null) {
            return plugin.tr("team.team-gone");
        }
        if (team.members().size() >= maxSize()) {
            return plugin.tr("team.target-team-full");
        }
        team.members().add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), team);
        broadcast(team, plugin.tr("team.joined-broadcast", "player", p.getName(), "team", team.name()));
        return null;
    }

    public String leave(Player p) {
        UHCTeam team = byPlayer.get(p.getUniqueId());
        if (team == null) {
            return plugin.tr("team.not-in-team");
        }
        chatMode.remove(p.getUniqueId());
        removeMember(team, p.getUniqueId());
        if (teams.containsKey(team.name().toLowerCase())) {
            broadcast(team, plugin.tr("team.left-broadcast", "player", p.getName()));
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
            plugin.send(p, plugin.tr("team.not-in-team"));
            return;
        }
        // Primero se colorea el formato y luego se inserta el mensaje, para que
        // los jugadores no puedan usar codigos de color en el chat.
        String line = UHCPlugin.color(plugin.tr("team.chat-format", "player", p.getName()))
                .replace("{message}", message);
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
