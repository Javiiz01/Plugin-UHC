package me.neouhc;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public final class UHCCommand implements TabExecutor {
   private static final List<String> SUBCOMMANDS = List.of("help", "party", "pvp", "teams", "check", "resume", "tprandom", "scenario", "border", "regen", "reset", "reload", "version");
   private static final List<String> SCENARIOS = List.of("cutclean", "timebomb");
   private static final List<String> RESETS = List.of("kills", "teams");
   private final NeoUHC plugin;

   public UHCCommand(NeoUHC plugin) {
      this.plugin = plugin;
   }

   private World worldFor(CommandSender sender) {
      return sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
   }

   private void help(CommandSender sender) {
      this.sendLines(sender, "help.players");
      if (sender.hasPermission("uhc.admin")) {
         this.sendLines(sender, "help.admin");
      }
   }

   private void sendLines(CommandSender sender, String key) {
      for (String line : this.plugin.lang().list(key)) {
         sender.sendMessage(NeoUHC.color(line));
      }
   }

   public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
      String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
      if (!sub.equals("help") && !sub.equals("version") && !sender.hasPermission("uhc.admin")) {
         this.plugin.msg(sender, "general.no-permission");
         return true;
      }

      switch (sub) {
         case "party":
            this.party(sender, args);
            break;
         case "pvp":
            this.pvp(sender, args);
            break;
         case "teams":
            this.teams(sender, args);
            break;
         case "check":
            this.check(sender);
            break;
         case "resume":
            String error = this.plugin.game().resume();
            if (error != null) {
               this.plugin.send(sender, error);
            }
            break;
         case "tprandom":
            int count = this.plugin.game().teleportAll(this.worldFor(sender));
            if (count < 0) {
               this.plugin.msg(sender, "uhc.tp-overworld");
            } else {
               this.plugin.msg(sender, "uhc.tp-done", "count", String.valueOf(count));
            }
            break;
         case "scenario":
            this.scenario(sender, args);
            break;
         case "border":
            this.border(sender, args);
            break;
         case "regen":
            this.regen(sender, args);
            break;
         case "reset":
            this.reset(sender, args);
            break;
         case "version":
            for (String line : this.plugin.lang().list("uhc.version-info", "version", this.plugin.version(), "server", this.plugin.serverName())) {
               sender.sendMessage(NeoUHC.color(line));
            }
            break;
         case "reload":
            this.plugin.reloadAll();
            this.plugin.msg(sender, "general.reloaded");
            break;
         default:
            this.help(sender);
      }

      return true;
   }

   private void party(CommandSender sender, String[] args) {
      String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
      switch (action) {
         case "start":
            String error = this.plugin.game().start(this.worldFor(sender));
            if (error != null) {
               this.plugin.send(sender, error);
            }
            break;
         case "stop":
            this.plugin.game().stop();
            this.plugin.msg(sender, "uhc.stopped");
            this.plugin.scoreboard().updateAll();
            break;
         case "reset":
            this.plugin.game().reset();
            this.plugin.msg(sender, "uhc.party-reset");
            break;
         default:
            this.plugin.msg(sender, "uhc.party-usage");
      }
   }

   private void pvp(CommandSender sender, String[] args) {
      if (args.length < 2) {
         String state = this.plugin.tr(this.plugin.isPvp() ? "uhc.pvp-state-on" : "uhc.pvp-state-off");
         this.plugin.msg(sender, "uhc.pvp-status-time", "state", state, "time", GameManager.human(this.plugin.game().cfgSeconds("game.pvp-enable", 20.0)));
      } else if (args[1].equalsIgnoreCase("on")) {
         this.plugin.announcePvp(true);
      } else if (args[1].equalsIgnoreCase("off")) {
         this.plugin.announcePvp(false);
      } else if (args[1].equalsIgnoreCase("time") && args.length >= 3) {
         Double parsed = parseSeconds(args[2]);
         if (parsed == null || parsed < 0.0 || parsed > 86400.0) {
            this.plugin.msg(sender, "uhc.border-invalid");
            return;
         }

         long seconds = Math.round(parsed);
         boolean running = this.plugin.game().setPvpTime(seconds);
         this.saveSetting("game.pvp-enable-minutes", 0, "game.pvp-enable-seconds", seconds);
         this.plugin.msg(sender, running ? "uhc.pvp-time-running" : "uhc.pvp-time-idle", "time", GameManager.human(seconds));
         this.plugin.scoreboard().updateAll();
      } else {
         this.plugin.msg(sender, "uhc.pvp-usage-time");
      }
   }

   private void saveSetting(Object... pairs) {
      File file = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration stored = YamlConfiguration.loadConfiguration(file);

      for (int i = 0; i < pairs.length; i += 2) {
         this.plugin.getConfig().set((String)pairs[i], pairs[i + 1]);
         stored.set((String)pairs[i], pairs[i + 1]);
      }

      try {
         stored.save(file);
      } catch (IOException ex) {
         this.plugin.getLogger().warning("Could not save config.yml: " + ex.getMessage());
      }
   }

   private void teams(CommandSender sender, String[] args) {
      if (args.length < 2 || !args[1].equalsIgnoreCase("random")) {
         this.plugin.msg(sender, "teams.usage");
         return;
      }

      if (this.plugin.game().isActive()) {
         this.plugin.msg(sender, "team.locked");
         return;
      }

      int max = this.plugin.teams().maxSize();
      int size = max;
      if (args.length >= 3) {
         try {
            size = Integer.parseInt(args[2]);
         } catch (NumberFormatException ex) {
            size = 0;
         }
      }

      if (size < 1 || size > max) {
         this.plugin.msg(sender, "teams.bad-size", "max", String.valueOf(max));
         return;
      }

      List<Player> players = this.plugin.game().teamlessPlayers();
      if (players.isEmpty()) {
         this.plugin.msg(sender, "teams.nobody");
         return;
      }

      int made = this.plugin.teams().randomize(players, size);
      this.plugin.msg(sender, "teams.done", "teams", String.valueOf(made), "players", String.valueOf(players.size()));
      this.plugin.scoreboard().updateAll();
   }

   private void check(CommandSender sender) {
      List<String> problems = new ArrayList<>();
      GameManager game = this.plugin.game();
      TeamManager teams = this.plugin.teams();
      if (game.isActive()) {
         problems.add(this.plugin.tr("check.running"));
      }

      if (this.plugin.store().exists() && !game.isActive()) {
         problems.add(this.plugin.tr("check.saved-game"));
      }

      List<String> noTeam = new ArrayList<>();
      List<String> dimension = new ArrayList<>();
      Set<String> groups = new HashSet<>();
      int players = 0;

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (game.wouldPlay(p)) {
            players++;
            groups.add(game.teamKey(p.getUniqueId()));
            if (teams.getTeam(p.getUniqueId()) == null) {
               noTeam.add(p.getName());
            }

            if (p.getWorld().getEnvironment() != World.Environment.NORMAL) {
               dimension.add(p.getName());
            }
         }
      }

      if (players == 0) {
         problems.add(this.plugin.tr("check.no-players"));
      } else if (groups.size() < 2) {
         problems.add(this.plugin.tr("check.one-group"));
      }

      if (!noTeam.isEmpty() && teams.maxSize() > 1) {
         problems.add(this.plugin.tr("check.no-team", "players", String.join(", ", noTeam)));
      }

      for (TeamManager.UHCTeam team : teams.all()) {
         if (team.members().size() < teams.maxSize()) {
            problems.add(this.plugin.tr("check.incomplete", "team", team.name(), "count", String.valueOf(team.members().size()), "max", String.valueOf(teams.maxSize())));
         }

         List<String> offline = new ArrayList<>();
         for (UUID id : team.members()) {
            if (Bukkit.getPlayer(id) == null) {
               String name = Bukkit.getOfflinePlayer(id).getName();
               offline.add(name != null ? name : "???");
            }
         }

         if (!offline.isEmpty()) {
            problems.add(this.plugin.tr("check.offline", "team", team.name(), "players", String.join(", ", offline)));
         }
      }

      if (!dimension.isEmpty()) {
         problems.add(this.plugin.tr("check.dimension", "players", String.join(", ", dimension)));
      }

      FileConfiguration cfg = this.plugin.getConfig();
      double initial = cfg.getDouble("game.initial-border-size", 0.0);
      double size = initial > 0.0 ? initial : (Bukkit.getWorlds().get(0)).getWorldBorder().getSize();
      if (size >= 1000000.0) {
         problems.add(this.plugin.tr("check.border-unset"));
      } else if (cfg.getDouble("border.final-size", 100.0) >= size) {
         problems.add(this.plugin.tr("check.border-final", "final", num(cfg.getDouble("border.final-size", 100.0)), "size", num(size)));
      }

      if (problems.isEmpty()) {
         this.plugin.msg(sender, "check.ok", "count", String.valueOf(players));
      } else {
         this.plugin.msg(sender, "check.header", "count", String.valueOf(problems.size()));

         for (String problem : problems) {
            sender.sendMessage(NeoUHC.color(problem));
         }
      }
   }

   private static String num(double value) {
      return value == Math.floor(value) ? String.valueOf((long)value) : String.valueOf(value);
   }

   private static Double coord(String arg, double base, boolean relativeAllowed) {
      try {
         if (arg.startsWith("~")) {
            if (!relativeAllowed) {
               return null;
            }

            String rest = arg.substring(1);
            return base + (rest.isEmpty() ? 0.0 : Double.parseDouble(rest.replace(',', '.')));
         } else {
            return Double.parseDouble(arg.replace(',', '.'));
         }
      } catch (NumberFormatException ex) {
         return null;
      }
   }

   private void border(CommandSender sender, String[] args) {
      World world = this.worldFor(sender);
      if (args.length == 1) {
         FileConfiguration c = this.plugin.getConfig();
         this.plugin
            .msg(
               sender,
               "uhc.border-status",
               "start",
               GameManager.human(this.plugin.game().cfgSeconds("border.shrink-start", 45.0)),
               "speed",
               GameManager.human(this.plugin.game().cfgSeconds("border.shrink-duration", 30.0)),
               "size",
               num(c.getDouble("border.final-size", 100.0))
            );
      } else {
         String sub = args[1].toLowerCase(Locale.ROOT);
         switch (sub) {
            case "reset":
               if (this.plugin.game().resetBorder(world)) {
                  this.plugin.broadcast(this.plugin.tr("uhc.border-reset"));
               } else {
                  this.plugin.msg(sender, "uhc.border-no-start");
               }
               break;
            case "center":
               this.borderCenter(sender, world, args);
               break;
            case "size":
               this.borderSize(sender, world, args);
               break;
            case "start":
            case "speed":
               this.borderMinutes(sender, sub, args);
               break;
            default:
               this.plugin.msg(sender, "uhc.border-usage");
         }

         this.plugin.scoreboard().updateAll();
      }
   }

   private void borderCenter(CommandSender sender, World world, String[] args) {
      if (args.length < 4) {
         this.plugin.msg(sender, "uhc.border-center-usage");
      } else {
         Location base = sender instanceof Player p ? p.getLocation() : null;
         Double x = coord(args[2], base == null ? 0.0 : base.getX(), base != null);
         Double z = coord(args[3], base == null ? 0.0 : base.getZ(), base != null);
         if (x != null && z != null && !(Math.abs(x) > 2.9999984E7) && !(Math.abs(z) > 2.9999984E7)) {
            world.getWorldBorder().setCenter(x, z);
            this.plugin.msg(sender, "uhc.border-center-set", "x", num(x), "z", num(z));
         } else {
            this.plugin.msg(sender, "uhc.border-invalid-coords");
         }
      }
   }

   private void borderSize(CommandSender sender, World world, String[] args) {
      if (args.length < 3) {
         this.plugin.msg(sender, "uhc.border-size-usage");
      } else {
         long seconds = 0L;

         double size;
         try {
            size = Double.parseDouble(args[2].replace(',', '.'));
            if (args.length >= 4) {
               seconds = Long.parseLong(args[3]);
            }
         } catch (NumberFormatException ex) {
            this.plugin.msg(sender, "uhc.border-size-usage");
            return;
         }

         if (!Double.isNaN(size) && !(size < 1.0) && !(size > 5.999997E7F) && seconds >= 0L) {
            if (seconds > 0L) {
               world.getWorldBorder().setSize(size, seconds);
               this.plugin.msg(sender, "uhc.border-size-moving", "size", num(size), "seconds", String.valueOf(seconds));
            } else {
               world.getWorldBorder().setSize(size);
               this.plugin.msg(sender, "uhc.border-size-set", "size", num(size));
            }
         } else {
            this.plugin.msg(sender, "uhc.border-invalid-size");
         }
      }
   }

   private static Double parseSeconds(String arg) {
      String a = arg.trim().toLowerCase(Locale.ROOT).replace(',', '.');
      double multiplier = 60.0;
      if (a.endsWith("s")) {
         multiplier = 1.0;
         a = a.substring(0, a.length() - 1);
      } else if (a.endsWith("m")) {
         a = a.substring(0, a.length() - 1);
      } else if (a.endsWith("h")) {
         multiplier = 3600.0;
         a = a.substring(0, a.length() - 1);
      }

      try {
         double value = Double.parseDouble(a) * multiplier;
         return !Double.isNaN(value) && !Double.isInfinite(value) ? value : null;
      } catch (NumberFormatException ex) {
         return null;
      }
   }

   private void borderMinutes(CommandSender sender, String sub, String[] args) {
      GameManager game = this.plugin.game();
      if (args.length < 3) {
         this.plugin.msg(sender, "uhc.border-usage");
      } else {
         Double parsed = parseSeconds(args[2]);
         if (parsed == null) {
            this.plugin.msg(sender, "uhc.border-invalid");
         } else {
            long seconds = Math.round(parsed);
            if (sub.equals("start")) {
               if (seconds < 0L) {
                  this.plugin.msg(sender, "uhc.border-invalid");
               } else if (game.hasBorderStarted()) {
                  this.plugin.msg(sender, "uhc.border-already-moving");
               } else {
                  boolean running = game.setBorderStart(seconds);
                  this.plugin.msg(sender, running ? "uhc.border-start-running" : "uhc.border-start-idle", "time", GameManager.human(seconds));
               }
            } else if (seconds < 1L) {
               this.plugin.msg(sender, "uhc.border-invalid");
            } else {
               boolean moving = game.setBorderSpeed(seconds);
               this.plugin.msg(sender, moving ? "uhc.border-speed-running" : "uhc.border-speed-idle", "time", GameManager.human(seconds));
            }
         }
      }
   }

   private void regen(CommandSender sender, String[] args) {
      if (args.length < 2) {
         this.plugin.msg(sender, "regen.status", "state", this.plugin.tr(this.plugin.naturalRegenAllowed() ? "general.enabled" : "general.disabled"),
               "time", GameManager.human(this.plugin.game().cfgSeconds("game.regen-disable", 10.0)));
      } else if (args[1].equalsIgnoreCase("on")) {
         this.plugin.setRegenOverride(true);
         this.plugin.broadcast(this.plugin.tr("uhc.regen-on"));
      } else if (args[1].equalsIgnoreCase("off")) {
         this.plugin.setRegenOverride(false);
         this.plugin.game().announceRegenOff();
      } else if (args[1].equalsIgnoreCase("time") && args.length >= 3) {
         Double parsed = parseSeconds(args[2]);
         if (parsed == null || parsed < 0.0 || parsed > 86400.0) {
            this.plugin.msg(sender, "uhc.border-invalid");
            return;
         }

         long seconds = Math.round(parsed);
         this.saveSetting("game.disable-natural-regen", true, "game.regen-disable-minutes", 0, "game.regen-disable-seconds", seconds);
         boolean running = this.plugin.game().setRegenTime(seconds);
         this.plugin.msg(sender, running ? "regen.time-running" : "regen.time-idle", "time", GameManager.human(seconds));
      } else {
         this.plugin.msg(sender, "regen.usage");
      }

      this.plugin.scoreboard().updateAll();
   }

   private void reset(CommandSender sender, String[] args) {
      String what = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
      switch (what) {
         case "kills":
            this.plugin.resetKills();
            this.plugin.msg(sender, "uhc.reset-kills");
            break;
         case "teams":
            if (this.plugin.game().isActive()) {
               this.plugin.msg(sender, "team.locked");
               return;
            }

            this.plugin.resetTeams();
            this.plugin.msg(sender, "uhc.reset-teams");
            break;
         default:
            this.plugin.msg(sender, "uhc.reset-usage");
            return;
      }

      this.plugin.scoreboard().updateAll();
   }

   private void scenario(CommandSender sender, String[] args) {
      if (args.length >= 2 && SCENARIOS.contains(args[1].toLowerCase(Locale.ROOT))) {
         String name = args[1].toLowerCase(Locale.ROOT);
         boolean value;
         if (args.length >= 3 && args[2].equalsIgnoreCase("on")) {
            value = true;
         } else if (args.length >= 3 && args[2].equalsIgnoreCase("off")) {
            value = false;
         } else {
            value = !this.plugin.getConfig().getBoolean("scenarios." + name, false);
         }

         this.plugin.getConfig().set("scenarios." + name, value);
         this.plugin.broadcast(this.plugin.tr("uhc.scenario-changed", "name", name, "state", this.plugin.tr(value ? "general.enabled" : "general.disabled")));
      } else {
         this.plugin.msg(sender, "uhc.scenario-status", "cutclean", this.state("cutclean"), "timebomb", this.state("timebomb"));
      }
   }

   private String state(String name) {
      return this.plugin.tr(this.plugin.getConfig().getBoolean("scenarios." + name, false) ? "general.enabled" : "general.disabled");
   }

   private static List<String> filter(List<String> options, String prefix) {
      List<String> out = new ArrayList<>();

      for (String o : options) {
         if (o.startsWith(prefix.toLowerCase(Locale.ROOT))) {
            out.add(o);
         }
      }

      return out;
   }

   public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
      if (!sender.hasPermission("uhc.admin")) {
         return args.length == 1 ? filter(List.of("help", "version"), args[0]) : List.of();
      }

      if (args.length == 1) {
         return filter(SUBCOMMANDS, args[0]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("party")) {
         return filter(List.of("start", "stop", "reset"), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("teams")) {
         return filter(List.of("random"), args[1]);
      }

      if (args.length == 3 && args[0].equalsIgnoreCase("pvp") && args[1].equalsIgnoreCase("time")) {
         return filter(List.of("30s", "5m", "10m", "20m"), args[2]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("pvp")) {
         return filter(List.of("on", "off", "time"), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("border")) {
         return filter(List.of("start", "speed", "size", "center", "reset"), args[1]);
      }

      if (args.length != 3 || !args[0].equalsIgnoreCase("border") || !args[1].equalsIgnoreCase("start") && !args[1].equalsIgnoreCase("speed")) {
         if ((args.length == 3 || args.length == 4) && args[0].equalsIgnoreCase("border") && args[1].equalsIgnoreCase("center")) {
            return List.of("~");
         } else if (args.length == 2 && args[0].equalsIgnoreCase("regen")) {
            return filter(List.of("on", "off", "time"), args[1]);
         } else if (args.length == 3 && args[0].equalsIgnoreCase("regen") && args[1].equalsIgnoreCase("time")) {
            return filter(List.of("5m", "10m", "20m"), args[2]);
         } else if (args.length == 2 && args[0].equalsIgnoreCase("scenario")) {
            return filter(SCENARIOS, args[1]);
         } else if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            return filter(RESETS, args[1]);
         } else {
            return args.length == 3 && args[0].equalsIgnoreCase("scenario") ? filter(List.of("on", "off"), args[2]) : List.of();
         }
      } else {
         return filter(List.of("30s", "1m", "5m", "10m"), args[2]);
      }
   }
}
