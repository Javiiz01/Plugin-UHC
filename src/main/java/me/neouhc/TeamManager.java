package me.neouhc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

public final class TeamManager {
   private static final long INVITE_MILLIS = 60000L;
   private final NeoUHC plugin;
   private final Map<String, TeamManager.UHCTeam> teams = new LinkedHashMap<>();
   private final Map<UUID, TeamManager.UHCTeam> byPlayer = new ConcurrentHashMap<>();
   private final Map<UUID, TeamManager.Invite> invites = new HashMap<>();
   private final Set<UUID> chatMode = ConcurrentHashMap.newKeySet();

   public TeamManager(NeoUHC plugin) {
      this.plugin = plugin;
   }

   public TeamManager.UHCTeam getTeam(UUID id) {
      return (TeamManager.UHCTeam)this.byPlayer.get(id);
   }

   public boolean sameTeam(UUID a, UUID b) {
      TeamManager.UHCTeam t = (TeamManager.UHCTeam)this.byPlayer.get(a);
      return t != null && t == this.byPlayer.get(b);
   }

   public TeamManager.UHCTeam find(String name) {
      return (TeamManager.UHCTeam)this.teams.get(name.toLowerCase());
   }

   public Collection<TeamManager.UHCTeam> all() {
      return this.teams.values();
   }

   public int maxSize() {
      return Math.max(1, this.plugin.getConfig().getInt("max-team-size", 3));
   }

   public String pendingInviteTeam(UUID id) {
      TeamManager.Invite inv = (TeamManager.Invite)this.invites.get(id);
      if (inv != null && inv.expiresAt() >= System.currentTimeMillis()) {
         TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.teams.get(inv.teamKey());
         return team == null ? null : team.name();
      } else {
         return null;
      }
   }

   public String colorOf(TeamManager.UHCTeam team) {
      return "&" + team.color();
   }

   public String rename(Player p, String newName) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(p.getUniqueId())) {
         return this.plugin.tr("team.leader-only");
      }

      if (!newName.matches("[A-Za-z0-9_]{3,16}")) {
         return this.plugin.tr("team.invalid-name-length");
      }

      String oldKey = team.name().toLowerCase();
      String newKey = newName.toLowerCase();
      if (!newKey.equals(oldKey) && this.teams.containsKey(newKey)) {
         return this.plugin.tr("team.name-taken");
      }

      long cooldown = Math.max(0L, this.plugin.getConfig().getLong("team.rename-cooldown-seconds", 30L)) * 1000L;
      long left = team.lastRename + cooldown - System.currentTimeMillis();
      if (team.lastRename > 0L && left > 0L) {
         return this.plugin.tr("team.rename-cooldown", "seconds", String.valueOf((long)Math.ceil(left / 1000.0)));
      }

      String oldName = team.name();
      this.teams.remove(oldKey);
      team.name = newName;
      team.lastRename = System.currentTimeMillis();
      this.teams.put(newKey, team);
      this.invites.replaceAll((id, inv) -> inv.teamKey().equals(oldKey) ? new TeamManager.Invite(newKey, inv.expiresAt()) : inv);
      this.broadcast(team, this.plugin.tr("team.rename-done", "player", p.getName(), "old", oldName, "team", newName));
      return null;
   }

   public String kick(Player leader, String targetName) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(leader.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(leader.getUniqueId())) {
         return this.plugin.tr("team.leader-only");
      }

      if (this.plugin.game().isActive()) {
         return this.plugin.tr("team.locked");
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
         return this.plugin.tr("team.kick-not-member", "player", targetName);
      }

      if (targetId.equals(leader.getUniqueId())) {
         return this.plugin.tr("team.kick-self-leader");
      }

      String name = Bukkit.getOfflinePlayer(targetId).getName();
      this.chatMode.remove(targetId);
      this.removeMember(team, targetId);
      this.broadcast(team, this.plugin.tr("team.kick-broadcast", "player", name != null ? name : targetName));
      Player target = Bukkit.getPlayer(targetId);
      if (target != null) {
         this.plugin.msg(target, "team.kicked", "team", team.name());
      }

      return null;
   }

   public String setColor(Player p, char code) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(p.getUniqueId())) {
         return this.plugin.tr("team.leader-only");
      }

      team.color = code;
      return null;
   }

   public String create(Player p, String name) {
      if (!name.matches("[A-Za-z0-9_]{3,16}")) {
         return this.plugin.tr("team.invalid-name-length");
      }

      if (this.byPlayer.containsKey(p.getUniqueId())) {
         return this.plugin.tr("team.already-in-team-now");
      }

      String key = name.toLowerCase();
      if (this.teams.containsKey(key)) {
         return this.plugin.tr("team.name-taken");
      }

      TeamManager.UHCTeam team = new TeamManager.UHCTeam(name, p.getUniqueId());
      this.teams.put(key, team);
      this.byPlayer.put(p.getUniqueId(), team);
      return null;
   }

   public String invite(Player leader, Player target) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(leader.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(leader.getUniqueId())) {
         return this.plugin.tr("team.not-leader");
      }

      if (target.equals(leader)) {
         return this.plugin.tr("team.cannot-invite-self");
      }

      if (this.byPlayer.containsKey(target.getUniqueId())) {
         return this.plugin.tr("team.target-in-team", "player", target.getName());
      }

      if (team.members().size() >= this.maxSize()) {
         return this.plugin.tr("team.team-full", "max", String.valueOf(this.maxSize()));
      }

      this.invites.put(target.getUniqueId(), new TeamManager.Invite(team.name().toLowerCase(), System.currentTimeMillis() + 60000L));
      return null;
   }

   public String accept(Player p, String wanted) {
      TeamManager.Invite inv = (TeamManager.Invite)this.invites.get(p.getUniqueId());
      if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
         this.invites.remove(p.getUniqueId());
         return this.plugin.tr("team.no-invites");
      }

      if (wanted != null && !wanted.equalsIgnoreCase(inv.teamKey())) {
         return this.plugin.tr("team.wrong-invite");
      }

      this.invites.remove(p.getUniqueId());
      if (this.byPlayer.containsKey(p.getUniqueId())) {
         return this.plugin.tr("team.already-in-team-now");
      }

      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.teams.get(inv.teamKey());
      if (team == null) {
         return this.plugin.tr("team.team-gone");
      }

      if (team.members().size() >= this.maxSize()) {
         return this.plugin.tr("team.target-team-full");
      }

      team.members().add(p.getUniqueId());
      this.byPlayer.put(p.getUniqueId(), team);
      this.broadcast(team, this.plugin.tr("team.joined-broadcast", "player", p.getName(), "team", team.name()));
      return null;
   }

   public String leave(Player p) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (this.plugin.game().isActive()) {
         return this.plugin.tr("team.locked");
      }

      if (team.leader().equals(p.getUniqueId())) {
         return this.plugin.tr("team.leader-must-disband");
      }

      this.chatMode.remove(p.getUniqueId());
      this.removeMember(team, p.getUniqueId());
      if (this.teams.containsKey(team.name().toLowerCase())) {
         this.broadcast(team, this.plugin.tr("team.left-broadcast", "player", p.getName()));
      }

      return null;
   }

   public String disband(Player p) {
      UHCTeam team = this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(p.getUniqueId())) {
         return this.plugin.tr("team.leader-only");
      }

      if (this.plugin.game().isActive()) {
         return this.plugin.tr("team.locked");
      }

      String key = team.name().toLowerCase();
      for (UUID id : team.members()) {
         this.byPlayer.remove(id);
         this.chatMode.remove(id);
      }

      team.members().clear();
      this.teams.remove(key);
      this.invites.values().removeIf(inv -> inv.teamKey().equals(key));
      this.plugin.broadcast(this.plugin.tr("team.disbanded", "team", team.name(), "player", p.getName()));
      return null;
   }

   public String transferLeader(Player p, String targetName) {
      UHCTeam team = this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         return this.plugin.tr("team.not-in-team");
      }

      if (!team.leader().equals(p.getUniqueId())) {
         return this.plugin.tr("team.leader-only");
      }

      for (UUID id : team.members()) {
         String name = Bukkit.getOfflinePlayer(id).getName();
         if (name != null && name.equalsIgnoreCase(targetName)) {
            if (id.equals(p.getUniqueId())) {
               return this.plugin.tr("team.leader-already");
            }

            team.leader = id;
            this.broadcast(team, this.plugin.tr("team.leader-changed", "old", p.getName(), "player", name));
            return null;
         }
      }

      return this.plugin.tr("team.kick-not-member", "player", targetName);
   }

   /** Puts the given players, in random order, into new teams of "size". Returns the number of teams made. */
   public int randomize(List<Player> players, int size) {
      List<Player> pool = new ArrayList<>(players);
      Collections.shuffle(pool);
      int made = 0;
      int number = 1;
      String colors = "cbade69352";

      for (int from = 0; from < pool.size(); from += size) {
         while (this.teams.containsKey("team" + number)) {
            number++;
         }

         List<Player> group = pool.subList(from, Math.min(pool.size(), from + size));
         UHCTeam team = new UHCTeam("Team" + number, group.get(0).getUniqueId());
         team.color = colors.charAt(made % colors.length());
         for (Player member : group) {
            team.members().add(member.getUniqueId());
            this.byPlayer.put(member.getUniqueId(), team);
            this.invites.remove(member.getUniqueId());
         }

         this.teams.put(team.name().toLowerCase(), team);
         this.broadcast(team, this.plugin.tr("teams.assigned", "team", team.name(), "players",
               group.stream().map(Player::getName).collect(Collectors.joining(", "))));
         made++;
      }

      return made;
   }

   void save(ConfigurationSection section) {
      for (UHCTeam team : this.teams.values()) {
         ConfigurationSection s = section.createSection(team.name());
         s.set("color", String.valueOf(team.color()));
         s.set("leader", team.leader().toString());
         s.set("members", team.members().stream().map(UUID::toString).collect(Collectors.toList()));
      }
   }

   void load(ConfigurationSection section) {
      this.clear();
      if (section == null) {
         return;
      }

      for (String name : section.getKeys(false)) {
         UHCTeam team = new UHCTeam(name, UUID.fromString(section.getString(name + ".leader")));
         team.color = section.getString(name + ".color", "b").charAt(0);
         team.members().clear();
         for (String id : section.getStringList(name + ".members")) {
            team.members().add(UUID.fromString(id));
            this.byPlayer.put(UUID.fromString(id), team);
         }

         this.teams.put(name.toLowerCase(), team);
      }
   }

   private void removeMember(TeamManager.UHCTeam team, UUID id) {
      team.members().remove(id);
      this.byPlayer.remove(id);
      if (team.members().isEmpty()) {
         this.teams.remove(team.name().toLowerCase());
      } else if (team.leader().equals(id)) {
         team.leader = (UUID)team.members().iterator().next();
      }
   }

   public void broadcast(TeamManager.UHCTeam team, String message) {
      for (UUID id : team.members()) {
         Player member = Bukkit.getPlayer(id);
         if (member != null) {
            this.plugin.send(member, message);
         }
      }
   }

   public boolean toggleChat(UUID id) {
      if (this.chatMode.remove(id)) {
         return false;
      }

      this.chatMode.add(id);
      return true;
   }

   public boolean inChatMode(UUID id) {
      return this.chatMode.contains(id);
   }

   public void sendTeamChat(Player p, String message) {
      TeamManager.UHCTeam team = (TeamManager.UHCTeam)this.byPlayer.get(p.getUniqueId());
      if (team == null) {
         this.chatMode.remove(p.getUniqueId());
         this.plugin.send(p, this.plugin.tr("team.not-in-team"));
      } else {
         String line = NeoUHC.color(this.plugin.tr("team.chat-format", "player", p.getName())).replace("{message}", message);

         for (UUID id : team.members()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
               member.sendMessage(line);
            }
         }
      }
   }

   public void clear() {
      this.teams.clear();
      this.byPlayer.clear();
      this.invites.clear();
      this.chatMode.clear();
   }

   private record Invite(String teamKey, long expiresAt) {
   }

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
         return this.name;
      }

      public char color() {
         return this.color;
      }

      public UUID leader() {
         return this.leader;
      }

      public Set<UUID> members() {
         return this.members;
      }
   }
}
