package me.neouhc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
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

public final class UHCScoreboard {
   private static final int MAX_LINES = 15;
   private static final Map<String, String[]> COLORS = new LinkedHashMap<>();
   private final NeoUHC plugin;
   private final Map<UUID, Scoreboard> boards = new HashMap<>();
   private BukkitTask task;

   public UHCScoreboard(NeoUHC plugin) {
      this.plugin = plugin;
   }

   public void start() {
      long interval = Math.max(2L, this.plugin.getConfig().getLong("scoreboard.update-ticks", 10L));
      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::updateAll, 1L, interval);
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
      }

      for (Player p : Bukkit.getOnlinePlayers()) {
         this.remove(p);
      }
   }

   public void remove(Player p) {
      this.boards.remove(p.getUniqueId());
      p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
   }

   public void reset() {
      for (Player p : Bukkit.getOnlinePlayers()) {
         this.remove(p);
         p.setPlayerListName(null);
      }

      this.boards.clear();
      this.updateAll();
   }

   public void updateAll() {
      for (Player p : Bukkit.getOnlinePlayers()) {
         this.update(p);
      }
   }

   private Scoreboard create() {
      Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
      Objective obj = sb.registerNewObjective("uhc", Criteria.DUMMY, "UHC");
      obj.setDisplaySlot(DisplaySlot.SIDEBAR);

      for (int i = 0; i < 15; i++) {
         Team t = sb.registerNewTeam("line" + i);
         t.addEntry(entry(i));
      }

      return sb;
   }

   private static String entry(int i) {
      return "§" + Integer.toHexString(i);
   }

   public void update(Player p) {
      Scoreboard sb = this.boards.computeIfAbsent(p.getUniqueId(), id -> this.create());
      if (p.getScoreboard() != sb) {
         p.setScoreboard(sb);
      }

      Objective obj = sb.getObjective("uhc");
      if (obj != null) {
         DisplaySlot slot = this.plugin.getConfig().getBoolean("scoreboard.enabled", true) ? DisplaySlot.SIDEBAR : null;
         if (obj.getDisplaySlot() != slot) {
            obj.setDisplaySlot(slot);
         }
         this.syncNametags(sb);
         this.syncHearts(sb);
         this.updateTabName(p);
         List<String> lines = this.buildLines(p);
         Map<String, String> vars = this.variables(p);
         String title = this.plugin.getConfig().getString("scoreboard.title", "&6&lUHC");
         obj.setDisplayName(NeoUHC.color(this.applyColors(fill(title, vars))));

         for (int i = 0; i < 15; i++) {
            Team t = sb.getTeam("line" + i);
            if (t != null) {
               if (i < lines.size()) {
                  String text = NeoUHC.color(lines.get(i));
                  if (text.length() > 128) {
                     text = text.substring(0, 128);
                  }

                  t.setPrefix(text);
                  obj.getScore(entry(i)).setScore(lines.size() - i);
               } else {
                  sb.resetScores(entry(i));
               }
            }
         }
      }
   }

   private List<String> buildLines(Player p) {
      List<String> template = this.plugin.getConfig().getStringList("scoreboard.lines");
      if (template.isEmpty()) {
         template = this.plugin.lang().list("scoreboard.sidebar");
      }

      TeamManager.UHCTeam team = this.plugin.teams().getTeam(p.getUniqueId());
      Map<String, String> vars = this.variables(p);
      List<String> out = new ArrayList<>();

      for (String raw : template) {
         if (raw.trim().equals("%team_members%")) {
            out.addAll(this.memberLines(p, team));
         } else {
            out.add(fill(raw, vars));
         }
      }

      if (out.size() > 15) {
         out = new ArrayList<>(out.subList(0, 15));
      }

      List<String> colored = new ArrayList<>();

      for (String line : out) {
         colored.add(this.applyColors(line));
      }

      return colored;
   }

   private Map<String, String> variables(Player p) {
      TeamManager.UHCTeam team = this.plugin.teams().getTeam(p.getUniqueId());
      String teamName = team == null ? this.text("no-team") : this.plugin.teams().colorOf(team) + team.name();
      String pvpText;
      if (this.plugin.isPvp()) {
         pvpText = this.text("pvp-on");
      } else if (this.plugin.game().pvpCountdownActive()) {
         pvpText = this.text("pvp-off-timer").replace("{time}", this.plugin.game().pvpRemainingText());
      } else {
         pvpText = this.text("pvp-off");
      }

      WorldBorder border = p.getWorld().getWorldBorder();
      Location c = border.getCenter();
      double radius = border.getSize() / 2.0;
      Location loc = p.getLocation();
      long dist = (long)Math.max(0.0, radius - Math.max(Math.abs(loc.getX() - c.getX()), Math.abs(loc.getZ() - c.getZ())));
      Map<String, String> vars = new HashMap<>();
      vars.put("%player%", p.getName());
      vars.put("%kills%", String.valueOf(this.plugin.getKills(p.getUniqueId())));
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
      vars.put("%time%", this.plugin.game().timeText());
      vars.put("%regen_timer%", this.regenText());
      vars.put("%pvp_timer%", this.plugin.game().pvpTimerText());
      vars.put("%border_timer%", this.plugin.game().borderTimerText());
      vars.put("%alive%", String.valueOf(this.plugin.game().aliveCount()));
      vars.put("%alive_teams%", String.valueOf(this.plugin.game().aliveTeamCount()));
      int deaths = this.plugin.getDeaths(p.getUniqueId());
      vars.put("%deaths%", String.valueOf(deaths));
      vars.put("%team_size%", String.valueOf(team == null ? 0 : team.members().size()));
      vars.put("%health%", String.valueOf((int)Math.ceil(p.getHealth())));
      vars.put("%ping%", String.valueOf(p.getPing()));
      vars.put("%x%", String.valueOf(loc.getBlockX()));
      vars.put("%y%", String.valueOf(loc.getBlockY()));
      vars.put("%z%", String.valueOf(loc.getBlockZ()));
      return vars;
   }

   private String regenText() {
      if (!this.plugin.naturalRegenAllowed()) {
         return this.text("regen-off");
      } else if (this.plugin.game().regenCountdownActive()) {
         return this.plugin.game().regenRemainingText();
      }

      boolean alwaysOn = this.plugin.getRegenOverride() != null || !this.plugin.getConfig().getBoolean("game.disable-natural-regen", true);
      return alwaysOn ? this.text("regen-on") : "--:--";
   }

   private static String fill(String text, Map<String, String> vars) {
      String line = text;

      for (Entry<String, String> e : vars.entrySet()) {
         line = line.replace(e.getKey(), e.getValue());
      }

      return line;
   }

   String text(String key) {
      String custom = this.plugin.getConfig().getString("scoreboard.texts." + key, "");
      return custom == null || custom.isEmpty() ? this.plugin.tr("scoreboard." + key) : custom;
   }

   private void syncHearts(Scoreboard sb) {
      Objective hp = sb.getObjective("uhc_hp");
      boolean wanted = this.plugin.getConfig().getBoolean("tab.hearts-below-name", true);
      if (wanted && hp == null) {
         hp = sb.registerNewObjective("uhc_hp", Criteria.HEALTH, NeoUHC.color("&c❤"));
         hp.setDisplaySlot(DisplaySlot.BELOW_NAME);
      } else if (!wanted && hp != null) {
         hp.unregister();
      }
   }

   private void updateTabName(Player p) {
      if (!this.plugin.getConfig().getBoolean("tab.enabled", true)) {
         p.setPlayerListName(null);
      } else {
         TeamManager.UHCTeam team = this.plugin.teams().getTeam(p.getUniqueId());
         String prefix = "";
         if (team != null && this.plugin.getConfig().getBoolean("nametag.enabled", true)) {
            prefix = this.plugin.tr("nametag.prefix", "team", team.name(), "color", this.plugin.teams().colorOf(team));
         }

         int health = (int)Math.ceil(p.getHealth());
         p.setPlayerListName(NeoUHC.color(this.plugin.tr("tab.format", "prefix", prefix, "player", p.getName(), "hearts", String.valueOf(health))));
      }
   }

   private String applyColors(String text) {
      String result = text;

      for (Entry<String, String[]> e : COLORS.entrySet()) {
         String value = this.plugin.getConfig().getString("scoreboard.colors." + e.getValue()[0], e.getValue()[1]);
         result = result.replace(e.getKey(), value);
      }

      return result;
   }

   private void syncNametags(Scoreboard sb) {
      Map<String, Team> stale = new HashMap<>();

      for (Team t : sb.getTeams()) {
         if (t.getName().startsWith("ut")) {
            stale.put(t.getName(), t);
         }
      }

      if (this.plugin.getConfig().getBoolean("nametag.enabled", true)) {
         for (TeamManager.UHCTeam ut : this.plugin.teams().all()) {
            String key = "ut" + Integer.toHexString(ut.name().toLowerCase().hashCode());
            Team bt = sb.getTeam(key);
            if (bt == null) {
               bt = sb.registerNewTeam(key);
            }

            stale.remove(key);
            bt.setPrefix(NeoUHC.color(this.plugin.tr("nametag.prefix", "team", ut.name(), "color", this.plugin.teams().colorOf(ut))));
            Set<String> wanted = new HashSet<>();

            for (UUID id : ut.members()) {
               Player member = Bukkit.getPlayer(id);
               if (member != null) {
                  wanted.add(member.getName());
               }
            }

            for (String entry : new ArrayList<String>(bt.getEntries())) {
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
            if (!id.equals(viewer.getUniqueId())) {
               OfflinePlayer op = Bukkit.getOfflinePlayer(id);
               String name = op.getName() != null ? op.getName() : "???";
               String format = op.isOnline() ? this.text("member-online") : this.text("member-offline");
               result.add(format.replace("%player%", name));
            }
         }
      }

      if (result.isEmpty()) {
         result.add(this.text("no-members"));
      }

      return result;
   }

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
}
