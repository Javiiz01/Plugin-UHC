package me.neouhc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.World.Environment;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.scheduler.BukkitTask;

public final class GameManager {
   private static final Set<Material> UNSAFE = Set.of(
      Material.MAGMA_BLOCK,
      Material.CACTUS,
      Material.FIRE,
      Material.SOUL_FIRE,
      Material.CAMPFIRE,
      Material.SOUL_CAMPFIRE,
      Material.POWDER_SNOW,
      Material.SWEET_BERRY_BUSH,
      Material.POINTED_DRIPSTONE
   );
   private final NeoUHC plugin;
   private State state = State.IDLE;
   private World world;
   private final Set<UUID> alive = new LinkedHashSet<>();
   private final Map<UUID, Away> away = new HashMap<>();
   private final Set<UUID> eliminatedAway = new HashSet<>();
   private final Map<UUID, Location> deathSpots = new HashMap<>();
   private final Set<UUID> deadSpectators = new HashSet<>();
   private BukkitTask task;
   private BukkitTask awayTask;
   private long elapsed;
   private long pvpAt;
   private long shrinkAt;
   private long shrinkDuration;
   private long shrinkEndAt;
   private int countdownLeft;
   private boolean pvpAuto;
   private boolean shrinkStarted;
   private boolean shrinkDone;
   private boolean autoEnd;
   private final Map<UUID, double[]> startBorders = new HashMap<>();
   private final AntiCamp antiCamp;
   private long protectionSeconds;
   private long regenAt;
   private boolean regenDone;

   public long cfgSeconds(String base, double defaultMinutes) {
      FileConfiguration c = this.plugin.getConfig();
      return (long)(c.getDouble(base + "-minutes", defaultMinutes) * 60.0) + c.getLong(base + "-seconds", 0L);
   }

   public static String human(long seconds) {
      long s = Math.max(0L, seconds);
      long m = s / 60L;
      long r = s % 60L;
      if (m == 0L) {
         return r + " s";
      } else {
         return r == 0L ? m + " min" : m + " min " + r + " s";
      }
   }

   public GameManager(NeoUHC plugin) {
      this.plugin = plugin;
      this.antiCamp = new AntiCamp(plugin);

      for (World w : Bukkit.getWorlds()) {
         this.snapshotBorder(w);
      }
   }

   private void snapshotBorder(World w) {
      WorldBorder b = w.getWorldBorder();
      this.startBorders.put(w.getUID(), new double[]{b.getCenter().getX(), b.getCenter().getZ(), b.getSize()});
   }

   public boolean resetBorder(World w) {
      double[] saved = this.startBorders.get(w.getUID());
      if (saved == null) {
         return false;
      }

      WorldBorder b = w.getWorldBorder();
      b.setCenter(saved[0], saved[1]);
      b.setSize(saved[2]);
      if (this.state == State.RUNNING && w.equals(this.world)) {
         this.shrinkStarted = false;
         this.shrinkDone = false;
         this.shrinkAt = this.elapsed + this.cfgSeconds("border.shrink-start", 45.0);
      }

      return true;
   }

   public State state() {
      return this.state;
   }

   public boolean isActive() {
      return this.state == State.STARTING || this.state == State.RUNNING;
   }

   public boolean isFrozen(UUID id) {
      return this.state == State.STARTING && this.alive.contains(id);
   }

   public boolean isStarting() {
      return this.state == State.STARTING;
   }

   String teamKey(UUID id) {
      TeamManager.UHCTeam t = this.plugin.teams().getTeam(id);
      return t != null ? "t:" + t.name().toLowerCase() : "p:" + id;
   }

   public int aliveCount() {
      if (this.state != State.IDLE) {
         return this.alive.size();
      }

      int n = 0;

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (p.getGameMode() != GameMode.SPECTATOR) {
            n++;
         }
      }

      return n;
   }

   public int aliveTeamCount() {
      Set<String> keys = new HashSet<>();
      if (this.state != State.IDLE) {
         for (UUID id : this.alive) {
            TeamManager.UHCTeam t = this.plugin.teams().getTeam(id);
            if (t != null) {
               keys.add(t.name().toLowerCase());
            }
         }
      } else {
         for (Player p : Bukkit.getOnlinePlayers()) {
            TeamManager.UHCTeam t = this.plugin.teams().getTeam(p.getUniqueId());
            if (p.getGameMode() != GameMode.SPECTATOR && t != null) {
               keys.add(t.name().toLowerCase());
            }
         }
      }

      return keys.size();
   }

   private int aliveGroupCount() {
      Set<String> keys = new HashSet<>();

      for (UUID id : this.alive) {
         keys.add(this.teamKey(id));
      }

      return keys.size();
   }

   private static String fmt(long seconds) {
      long s = Math.max(0L, seconds);
      long h = s / 3600L;
      long m = s % 3600L / 60L;
      long sec = s % 60L;
      return h > 0L ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%02d:%02d", m, sec);
   }

   public String timeText() {
      return this.state != State.RUNNING && this.state != State.ENDED ? "--:--" : fmt(this.elapsed);
   }

   public String pvpTimerText() {
      if (this.plugin.isPvp()) {
         return this.plugin.scoreboard().text("pvp-timer-active");
      } else {
         return this.state == State.RUNNING && !this.pvpAuto ? fmt(this.pvpAt - this.elapsed) : "--:--";
      }
   }

   public boolean pvpCountdownActive() {
      return this.state == State.RUNNING && !this.pvpAuto;
   }

   public String pvpRemainingText() {
      return fmt(this.pvpAt - this.elapsed);
   }

   public String borderTimerText() {
      if (this.state != State.RUNNING) {
         return "--:--";
      } else if (!this.shrinkStarted) {
         return fmt(this.shrinkAt - this.elapsed);
      } else {
         return !this.shrinkDone ? this.plugin.scoreboard().text("border-shrinking") : this.plugin.scoreboard().text("border-finished");
      }
   }

   public String start(World w) {
      if (this.isActive()) {
         return this.plugin.tr("game.already-running-party");
      }

      if (w.getEnvironment() != Environment.NORMAL) {
         return this.plugin.tr("game.need-overworld");
      }

      FileConfiguration cfg = this.plugin.getConfig();
      this.plugin.celebration().stop();
      if (cfg.getBoolean("teams.auto-on-start", false)) {
         this.plugin.teams().randomize(this.teamlessPlayers(), this.plugin.teams().maxSize());
      }

      this.world = w;
      double initialBorder = cfg.getDouble("game.initial-border-size", 0.0);
      if (initialBorder > 0.0) {
         w.getWorldBorder().setSize(initialBorder);
      }

      this.snapshotBorder(w);
      this.plugin.resetKills();
      this.plugin.setRegenOverride(null);
      this.alive.clear();
      this.away.clear();
      this.deathSpots.clear();
      this.antiCamp.reset();
      this.plugin.combatLog().clear();
      this.protectionSeconds = Math.max(0L, cfg.getLong("game.protection-seconds", 30L));

      for (Player p : Bukkit.getOnlinePlayers()) {
         boolean wasDead = this.deadSpectators.remove(p.getUniqueId());
         if (p.getGameMode() != GameMode.SPECTATOR || wasDead) {
            this.alive.add(p.getUniqueId());
            this.preparePlayer(p, cfg.getBoolean("game.clear-inventory-on-start", false));
         }
      }

      if (this.alive.isEmpty()) {
         return this.plugin.tr("game.no-players");
      }

      this.plugin.store().delete();
      this.teleportAll(w);
      this.plugin.setPvp(false);
      this.autoEnd = this.aliveGroupCount() >= 2;
      this.pvpAt = this.cfgSeconds("game.pvp-enable", 20.0);
      this.shrinkAt = this.cfgSeconds("border.shrink-start", 45.0);
      this.regenAt = this.cfgSeconds("game.regen-disable", 10.0);
      this.regenDone = false;
      this.shrinkDuration = Math.max(1L, this.cfgSeconds("border.shrink-duration", 30.0));
      this.pvpAuto = false;
      this.shrinkStarted = false;
      this.shrinkDone = false;
      this.elapsed = 0L;
      this.countdownLeft = Math.max(1, cfg.getInt("game.start-countdown", 10));
      this.state = State.STARTING;
      if (this.task != null) {
         this.task.cancel();
      }

      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 20L, 20L);
      this.plugin.broadcast(this.plugin.tr("game.starting", "seconds", String.valueOf(this.countdownLeft)));
      this.plugin.scoreboard().updateAll();
      return null;
   }

   private void preparePlayer(Player p, boolean clearInventory) {
      p.setGameMode(GameMode.SURVIVAL);
      p.setHealth(20.0);
      p.setFoodLevel(20);
      p.setSaturation(20.0F);
      p.setFireTicks(0);
      p.setLevel(0);
      p.setExp(0.0F);

      for (PotionEffect effect : p.getActivePotionEffects()) {
         p.removePotionEffect(effect.getType());
      }

      if (clearInventory) {
         p.getInventory().clear();
         p.getInventory().setArmorContents(new ItemStack[4]);
         p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
      }
   }

   public List<Player> teamlessPlayers() {
      List<Player> out = new ArrayList<>();

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (this.wouldPlay(p) && this.plugin.teams().getTeam(p.getUniqueId()) == null) {
            out.add(p);
         }
      }

      return out;
   }

   public boolean wouldPlay(Player p) {
      return p.getGameMode() != GameMode.SPECTATOR || this.deadSpectators.contains(p.getUniqueId());
   }

   public boolean isAlive(UUID id) {
      return this.alive.contains(id);
   }

   public boolean isProtected(UUID id) {
      return this.state == State.RUNNING && this.elapsed < this.protectionSeconds && this.alive.contains(id);
   }

   public boolean setPvpTime(long seconds) {
      if (this.state == State.RUNNING && !this.pvpAuto) {
         this.pvpAt = this.elapsed + seconds;
         return true;
      }

      if (this.state == State.STARTING) {
         this.pvpAt = seconds;
      }

      return false;
   }

   private boolean regenTimerEnabled() {
      return this.plugin.getConfig().getBoolean("game.disable-natural-regen", true);
   }

   public boolean isRegenDisabled() {
      return this.isActive() && this.regenDone && this.regenTimerEnabled();
   }

   public boolean regenCountdownActive() {
      return this.state == State.RUNNING && !this.regenDone && this.regenTimerEnabled() && this.plugin.getRegenOverride() == null;
   }

   public String regenRemainingText() {
      return fmt(this.regenAt - this.elapsed);
   }

   public void announceRegenOff() {
      if (this.state == State.RUNNING) {
         this.regenDone = true;
      }

      this.plugin.broadcast(this.plugin.tr("uhc.regen-off"));
      this.plugin.broadcastTitle(this.plugin.tr("regen.title"), this.plugin.tr("regen.subtitle"));
      this.plugin.playSound("regen-disabled");
   }

   public boolean setRegenTime(long seconds) {
      if (this.regenCountdownActive()) {
         this.regenAt = this.elapsed + seconds;
         return true;
      }

      if (this.state == State.STARTING) {
         this.regenAt = seconds;
      }

      return false;
   }

   public void reset() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      if (this.world != null) {
         this.resetBorder(this.world);
      }

      this.state = State.IDLE;
      this.alive.clear();
      this.away.clear();
      this.eliminatedAway.clear();
      this.deathSpots.clear();
      this.antiCamp.reset();
      this.elapsed = 0L;
      this.pvpAt = 0L;
      this.shrinkAt = 0L;
      this.protectionSeconds = 0L;
      this.regenDone = false;
      this.pvpAuto = false;
      this.shrinkStarted = false;
      this.shrinkDone = false;

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (this.deadSpectators.remove(p.getUniqueId())) {
            p.setGameMode(GameMode.SURVIVAL);
         }
      }

      this.plugin.celebration().stop();
      this.plugin.combatLog().clear();
      this.plugin.resetKills();
      this.plugin.setRegenOverride(null);
      this.plugin.setPvp(this.plugin.getConfig().getBoolean("pvp-default", false));
      this.plugin.store().delete();
      this.plugin.scoreboard().reset();
   }

   public void stop() {
      if (this.state != State.IDLE) {
         this.plugin.store().delete();
      }

      this.plugin.celebration().stop();
      this.antiCamp.reset();
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      if (this.world != null && this.shrinkStarted && !this.shrinkDone) {
         WorldBorder border = this.world.getWorldBorder();
         border.setSize(border.getSize());
      }

      this.state = State.IDLE;
      this.regenDone = false;
      this.alive.clear();
      this.away.clear();
      this.deathSpots.clear();
   }

   public void shutdown() {
      this.save();

      if (this.awayTask != null) {
         this.awayTask.cancel();
         this.awayTask = null;
      }

      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }

   private void tick() {
      if (this.state != State.STARTING) {
         if (this.state == State.RUNNING) {
            this.elapsed++;
            if (this.protectionSeconds > 0L && this.elapsed == this.protectionSeconds) {
               this.plugin.broadcast(this.plugin.tr("game.protection-end"));
            }

            if (!this.pvpAuto && this.elapsed >= this.pvpAt) {
               this.pvpAuto = true;
               this.plugin.announcePvp(true);
            }

            if (this.regenCountdownActive() && this.elapsed >= this.regenAt) {
               this.announceRegenOff();
            }

            if (!this.shrinkStarted && this.elapsed >= this.shrinkAt) {
               this.startShrink();
            }

            if (this.shrinkStarted && !this.shrinkDone && this.elapsed >= this.shrinkEndAt) {
               this.shrinkDone = true;
            }

            this.checkWin();
            if (this.state == State.RUNNING) {
               this.antiCamp.tick(this.alive);
               if (this.elapsed % 5L == 0L) {
                  this.save();
               }
            }
         }
      } else if (this.countdownLeft <= 0) {
         this.state = State.RUNNING;
         this.elapsed = 0L;
         this.plugin.broadcastTitle(this.plugin.tr("game.go-title"), this.plugin.tr("game.go-subtitle"));
         this.plugin.broadcast(this.plugin.tr("game.started", "time", fmt(this.pvpAt)));
         this.plugin.playSound("start");
         if (this.protectionSeconds > 0L) {
            this.plugin.broadcast(this.plugin.tr("game.protection-start", "time", human(this.protectionSeconds)));
         }

         if (this.regenTimerEnabled() && this.regenAt <= 0L) {
            this.regenDone = true;
            this.plugin.broadcast(this.plugin.tr("uhc.regen-off"));
         }

         this.save();
         this.plugin.scoreboard().updateAll();
      } else {
         for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendTitle(NeoUHC.color(this.plugin.tr("game.countdown", "number", String.valueOf(this.countdownLeft))), "", 0, 25, 5);
         }

         this.plugin.playSound("countdown");
         this.countdownLeft--;
      }
   }

   private void startShrink() {
      this.shrinkStarted = true;
      this.shrinkEndAt = this.elapsed + this.shrinkDuration;
      FileConfiguration cfg = this.plugin.getConfig();
      double finalSize = Math.max(1.0, cfg.getDouble("border.final-size", 100.0));
      this.world.getWorldBorder().setSize(finalSize, this.shrinkDuration);
      this.plugin.broadcastTitle(this.plugin.tr("game.border-title"), this.plugin.tr("game.border-subtitle"));
      this.plugin.broadcast(this.plugin.tr("game.border-broadcast", "size", String.valueOf(Math.round(finalSize)), "time", fmt(this.shrinkDuration)));
      this.plugin.playSound("border-shrink");
   }

   public boolean isBorderMoving() {
      return this.state == State.RUNNING && this.shrinkStarted && !this.shrinkDone;
   }

   public boolean hasBorderStarted() {
      return this.state == State.RUNNING && this.shrinkStarted;
   }

   public boolean setBorderSpeed(long seconds) {
      this.shrinkDuration = Math.max(1L, seconds);
      this.plugin.getConfig().set("border.shrink-duration-minutes", this.shrinkDuration / 60.0);
      this.plugin.getConfig().set("border.shrink-duration-seconds", 0);
      if (this.isBorderMoving() && this.world != null) {
         double finalSize = Math.max(1.0, this.plugin.getConfig().getDouble("border.final-size", 100.0));
         this.world.getWorldBorder().setSize(finalSize, this.shrinkDuration);
         this.shrinkEndAt = this.elapsed + this.shrinkDuration;
         this.plugin.broadcast(this.plugin.tr("game.border-speedup", "size", String.valueOf(Math.round(finalSize)), "time", human(this.shrinkDuration)));
         this.plugin.playSound("border-shrink");
         return true;
      } else {
         return false;
      }
   }

   public boolean setBorderStart(long seconds) {
      long secs = Math.max(0L, seconds);
      if (this.state == State.RUNNING) {
         this.shrinkAt = this.elapsed + secs;
         if (this.shrinkAt <= this.elapsed && !this.shrinkStarted) {
            this.startShrink();
         }

         return true;
      } else {
         if (this.state == State.STARTING) {
            this.shrinkAt = secs;
         }

         this.plugin.getConfig().set("border.shrink-start-minutes", secs / 60.0);
         this.plugin.getConfig().set("border.shrink-start-seconds", 0);
         return false;
      }
   }

   public void onDeath(Player p) {
      this.deathSpots.put(p.getUniqueId(), p.getLocation());
      if (this.state == State.RUNNING) {
         if (this.alive.remove(p.getUniqueId())) {
            this.away.remove(p.getUniqueId());
            Bukkit.getScheduler().runTask(this.plugin, () -> {
               this.checkWin();
               this.save();
            });
         }
      }
   }

   public void onRespawn(PlayerRespawnEvent e) {
      Player p = e.getPlayer();
      if (this.plugin.getConfig().getBoolean("game.spectator-on-death", true)) {
         Location spot = this.deathSpots.get(p.getUniqueId());
         if (spot != null && spot.getWorld() != null && spot.getY() > spot.getWorld().getMinHeight()) {
            e.setRespawnLocation(spot);
         }

         this.deadSpectators.add(p.getUniqueId());
         Bukkit.getScheduler().runTask(this.plugin, () -> {
            p.setGameMode(GameMode.SPECTATOR);
            this.plugin.msg(p, "spectate.hint");
         });
      }
   }

   private List<ItemStack> snapshot(Player p) {
      List<ItemStack> items = new ArrayList<>();

      for (ItemStack it : p.getInventory().getContents()) {
         if (it != null && !it.getType().isAir()) {
            items.add(it.clone());
         }
      }

      return items;
   }

   public void startAwayTask() {
      this.awayTask = Bukkit.getScheduler().runTaskTimer(this.plugin, this::awayTick, 20L, 20L);
   }

   public void onQuit(Player p, boolean combat, String opponent) {
      UUID id = p.getUniqueId();
      boolean inGame = this.state == State.RUNNING && this.alive.contains(id);
      if ((inGame || combat) && !this.away.containsKey(id)) {
         FileConfiguration cfg = this.plugin.getConfig();
         long limit = combat ? Math.max(0L, cfg.getLong("combat-log.reconnect-seconds", 60L)) : Math.max(0L, this.cfgSeconds("game.reconnect", 5.0));
         this.away.put(id, new Away(System.currentTimeMillis(), limit, p.getLocation().clone(), this.snapshot(p), combat));
         if (combat) {
            this.plugin.broadcast(this.plugin.tr("game.away-combat", "player", p.getName(), "opponent", opponent != null ? opponent : "?", "time", fmt(limit)));
         } else {
            this.plugin.broadcast(this.plugin.tr("game.away", "player", p.getName(), "time", fmt(limit)));
         }
      }
   }

   public void onJoin(Player p) {
      UUID id = p.getUniqueId();
      boolean wasEliminated = this.eliminatedAway.remove(id);
      if (wasEliminated) {
         p.getInventory().clear();
         p.getInventory().setArmorContents(new ItemStack[4]);
         p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
         p.setLevel(0);
         p.setExp(0.0F);
         if (!this.isActive() && this.plugin.getConfig().getBoolean("game.spectator-on-death", true)) {
            this.deadSpectators.add(id);
            Bukkit.getScheduler().runTask(this.plugin, () -> p.setGameMode(GameMode.SPECTATOR));
         }
      }

      if (this.away.remove(id) != null) {
         this.plugin.broadcast(this.plugin.tr("game.reconnected", "player", p.getName()));
      }

      if (this.isActive() && !this.alive.contains(id)) {
         if (wasEliminated || !p.hasPermission("uhc.admin")) {
            Bukkit.getScheduler().runTask(this.plugin, () -> {
               p.setGameMode(GameMode.SPECTATOR);
               this.plugin.msg(p, "game.spectator-join");
               this.plugin.msg(p, "spectate.hint");
            });
         }
      }
   }

   private void awayTick() {
      if (!this.away.isEmpty()) {
         long now = System.currentTimeMillis();
         boolean eliminated = false;

         for (Entry<UUID, Away> en : new ArrayList<Entry<UUID, Away>>(this.away.entrySet())) {
            Away a = en.getValue();
            long remaining = a.limit - (now - a.sinceMs) / 1000L;
            if (remaining <= 0L) {
               this.eliminateAway(en.getKey(), a);
               eliminated = true;
            } else {
               for (long mark : new long[]{60L, 30L, 10L}) {
                  if (remaining <= mark && mark < a.limit && a.announced.add(mark)) {
                     String name = Bukkit.getOfflinePlayer(en.getKey()).getName();
                     this.plugin
                        .broadcast(
                           this.plugin
                              .tr(a.combat ? "game.away-countdown-combat" : "game.away-countdown", "player", name != null ? name : "?", "time", fmt(remaining))
                        );
                     break;
                  }
               }
            }
         }

         if (eliminated) {
            this.checkWin();
         }
      }
   }

   private void eliminateAway(UUID id, Away a) {
      this.alive.remove(id);
      this.away.remove(id);
      this.eliminatedAway.add(id);
      OfflinePlayer op = Bukkit.getOfflinePlayer(id);
      String name = op.getName() != null ? op.getName() : this.plugin.tr("game.unknown-player");
      this.plugin.broadcast(this.plugin.tr(a.combat ? "game.away-died" : "game.eliminated-disconnect", "player", name));
      this.plugin.addDeath(id);
      if (a.loc != null && a.loc.getWorld() != null) {
         PlayerProfile profile = op.getPlayerProfile();
         ItemStack head = this.plugin.createHead(name, profile);
         this.plugin.timeBomb().spawn(name, a.loc, a.loot, head, profile, this.plugin.getConfig().getBoolean("scenarios.timebomb", true));
         if (this.plugin.getConfig().getBoolean("death-lightning", true)) {
            a.loc.getWorld().strikeLightningEffect(a.loc);
         }
      }
   }

   private void checkWin() {
      if (this.state == State.RUNNING && this.autoEnd) {
         Set<String> teamsAlive = new HashSet<>();

         for (UUID id : this.alive) {
            teamsAlive.add(this.teamKey(id));
         }

         if (teamsAlive.size() <= 1) {
            this.endGame();
         }
      }
   }

   private void endGame() {
      this.state = State.ENDED;
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      if (this.alive.isEmpty()) {
         this.plugin.broadcast(this.plugin.tr("game.no-winners-chat"));
         this.plugin.broadcastTitle(this.plugin.tr("game.no-winners-title"), "");
      } else {
         UUID first = (UUID)this.alive.iterator().next();
         TeamManager.UHCTeam team = this.plugin.teams().getTeam(first);
         List<String> names = new ArrayList<>();

         for (UUID id : this.alive) {
            String n = Bukkit.getOfflinePlayer(id).getName();
            if (n != null) {
               names.add(n);
            }
         }

         String who = team != null ? this.plugin.tr("game.team-winner", "team", team.name()) : (names.isEmpty() ? "???" : (String)names.get(0));
         this.plugin.broadcast(this.plugin.tr("game.victory-chat", "winner", who, "players", String.join(", ", names)));
         this.plugin.broadcastTitle(this.plugin.tr("game.victory-title"), this.plugin.tr("game.victory-subtitle", "winner", who));
         this.plugin.celebration().start(new ArrayList<>(this.alive));
      }

      this.away.clear();
      this.antiCamp.reset();
      this.plugin.combatLog().clear();
      this.plugin.store().delete();

      this.plugin.playSound("start");
      this.plugin.scoreboard().updateAll();
   }

   public int teleportAll(World w) {
      if (w.getEnvironment() != Environment.NORMAL) {
         return -1;
      }

      Map<String, Location> spots = new HashMap<>();
      int count = 0;

      for (Player target : Bukkit.getOnlinePlayers()) {
         if (target.getGameMode() != GameMode.SPECTATOR) {
            String key = this.teamKey(target.getUniqueId());
            Location spot = spots.get(key);
            if (spot == null) {
               spot = this.randomLocation(w, spots.values());
               spots.put(key, spot);
            }

            Location dest = spot.clone();
            dest.setYaw(target.getLocation().getYaw());
            dest.setPitch(target.getLocation().getPitch());
            target.teleport(dest);
            count++;
         }
      }

      return count;
   }

   private Location randomLocation(World w, Collection<Location> taken) {
      WorldBorder border = w.getWorldBorder();
      Location c = border.getCenter();
      double margin = this.plugin.getConfig().getDouble("tp-border-margin", 10.0);
      double half = Math.max(1.0, border.getSize() / 2.0 - margin);
      double wanted = Math.max(0.0, this.plugin.getConfig().getDouble("tp-min-team-distance", 100.0));
      ThreadLocalRandom r = ThreadLocalRandom.current();

      for (double min = wanted; ; min /= 2.0) {
         int looked = 0;

         for (int i = 0; i < 200 && looked < 20; i++) {
            int x = (int)Math.floor(c.getX() + r.nextDouble(-half, half));
            int z = (int)Math.floor(c.getZ() + r.nextDouble(-half, half));
            if (!farEnough(x + 0.5, z + 0.5, taken, min)) {
               continue;
            }

            looked++;
            int y = w.getHighestBlockYAt(x, z);
            Block ground = w.getBlockAt(x, y, z);
            if (!ground.isLiquid() && !Tag.LEAVES.isTagged(ground.getType()) && !UNSAFE.contains(ground.getType())) {
               Location dest = new Location(w, x + 0.5, y + 1, z + 0.5);
               if (border.isInside(dest)) {
                  return dest;
               }
            }
         }

         if (min < 1.0) {
            break;
         }
      }

      int y = w.getHighestBlockYAt(c.getBlockX(), c.getBlockZ());
      return new Location(w, c.getX(), y + 1, c.getZ());
   }

   private static boolean farEnough(double x, double z, Collection<Location> taken, double min) {
      for (Location other : taken) {
         if (Math.hypot(x - other.getX(), z - other.getZ()) < min) {
            return false;
         }
      }

      return true;
   }

   public void save() {
      if (this.state != State.RUNNING || this.world == null) {
         return;
      }

      YamlConfiguration y = new YamlConfiguration();
      y.set("world", this.world.getName());
      y.set("elapsed", this.elapsed);
      y.set("pvp-at", this.pvpAt);
      y.set("pvp-auto", this.pvpAuto);
      y.set("pvp", this.plugin.isPvp());
      y.set("protection", this.protectionSeconds);
      y.set("shrink-at", this.shrinkAt);
      y.set("regen-at", this.regenAt);
      y.set("regen-done", this.regenDone);
      y.set("regen-override", this.plugin.getRegenOverride());
      y.set("shrink-duration", this.shrinkDuration);
      y.set("shrink-end-at", this.shrinkEndAt);
      y.set("shrink-started", this.shrinkStarted);
      y.set("shrink-done", this.shrinkDone);
      y.set("auto-end", this.autoEnd);
      WorldBorder b = this.world.getWorldBorder();
      y.set("border.x", b.getCenter().getX());
      y.set("border.z", b.getCenter().getZ());
      y.set("border.size", b.getSize());
      double[] start = this.startBorders.get(this.world.getUID());
      if (start != null) {
         y.set("start-border.x", start[0]);
         y.set("start-border.z", start[1]);
         y.set("start-border.size", start[2]);
      }

      for (UUID id : this.alive) {
         String base = "alive." + id;
         Player p = Bukkit.getPlayer(id);
         Away gone = this.away.get(id);
         if (gone != null) {
            y.set(base + ".location", gone.loc);
            y.set(base + ".items", gone.loot);
         } else if (p != null) {
            y.set(base + ".location", p.getLocation());
            y.set(base + ".items", this.snapshot(p));
         } else {
            y.set(base + ".location", null);
            y.set(base + ".items", new ArrayList<ItemStack>());
         }
      }

      y.set("dead-spectators", strings(this.deadSpectators));
      y.set("eliminated-away", strings(this.eliminatedAway));
      this.plugin.kills().forEach((id, n) -> y.set("kills." + id, n));
      this.plugin.deaths().forEach((id, n) -> y.set("deaths." + id, n));
      this.plugin.teams().save(y.createSection("teams"));
      this.plugin.store().write(y);
   }

   private static List<String> strings(Set<UUID> ids) {
      List<String> out = new ArrayList<>();

      for (UUID id : ids) {
         out.add(id.toString());
      }

      return out;
   }

   public String resume() {
      if (this.isActive()) {
         return this.plugin.tr("game.already-running-party");
      }

      YamlConfiguration y = this.plugin.store().read();
      if (y == null) {
         return this.plugin.tr("resume.nothing");
      }

      World w = Bukkit.getWorld(y.getString("world", ""));
      if (w == null) {
         return this.plugin.tr("resume.no-world", "world", y.getString("world", "?"));
      }

      this.world = w;
      this.plugin.celebration().stop();
      this.plugin.combatLog().clear();
      this.plugin.teams().load(y.getConfigurationSection("teams"));
      this.elapsed = y.getLong("elapsed");
      this.pvpAt = y.getLong("pvp-at");
      this.pvpAuto = y.getBoolean("pvp-auto");
      this.protectionSeconds = y.getLong("protection");
      this.shrinkAt = y.getLong("shrink-at");
      this.regenAt = y.getLong("regen-at");
      this.regenDone = y.getBoolean("regen-done", true);
      this.plugin.setRegenOverride(y.contains("regen-override") ? y.getBoolean("regen-override") : null);
      this.shrinkDuration = Math.max(1L, y.getLong("shrink-duration"));
      this.shrinkEndAt = y.getLong("shrink-end-at");
      this.shrinkStarted = y.getBoolean("shrink-started");
      this.shrinkDone = y.getBoolean("shrink-done");
      this.autoEnd = y.getBoolean("auto-end");
      WorldBorder b = w.getWorldBorder();
      b.setCenter(y.getDouble("border.x"), y.getDouble("border.z"));
      b.setSize(y.getDouble("border.size"));
      if (this.shrinkStarted && !this.shrinkDone) {
         double finalSize = Math.max(1.0, this.plugin.getConfig().getDouble("border.final-size", 100.0));
         b.setSize(finalSize, Math.max(1L, this.shrinkEndAt - this.elapsed));
      }

      if (y.contains("start-border.size")) {
         this.startBorders.put(w.getUID(), new double[]{y.getDouble("start-border.x"), y.getDouble("start-border.z"), y.getDouble("start-border.size")});
      }

      this.plugin.resetKills();
      this.readCounts(y.getConfigurationSection("kills"), this.plugin.kills());
      this.readCounts(y.getConfigurationSection("deaths"), this.plugin.deaths());
      this.alive.clear();
      this.away.clear();
      this.deathSpots.clear();
      this.antiCamp.reset();
      this.deadSpectators.clear();
      this.eliminatedAway.clear();

      for (String id : y.getStringList("dead-spectators")) {
         this.deadSpectators.add(UUID.fromString(id));
      }

      for (String id : y.getStringList("eliminated-away")) {
         this.eliminatedAway.add(UUID.fromString(id));
      }

      long reconnect = Math.max(0L, this.cfgSeconds("game.reconnect", 5.0));
      ConfigurationSection saved = y.getConfigurationSection("alive");
      if (saved != null) {
         for (String key : saved.getKeys(false)) {
            UUID id = UUID.fromString(key);
            this.alive.add(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
               p.setGameMode(GameMode.SURVIVAL);
            } else {
               List<ItemStack> loot = new ArrayList<>();

               for (Object item : saved.getList(key + ".items", new ArrayList<>())) {
                  if (item instanceof ItemStack stack) {
                     loot.add(stack);
                  }
               }

               this.away.put(id, new Away(System.currentTimeMillis(), reconnect, saved.getLocation(key + ".location"), loot, false));
            }
         }
      }

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (this.eliminatedAway.remove(p.getUniqueId())) {
            p.getInventory().clear();
            p.getInventory().setArmorContents(new ItemStack[4]);
            p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
         }

         if (!this.alive.contains(p.getUniqueId()) && !p.hasPermission("uhc.admin")) {
            p.setGameMode(GameMode.SPECTATOR);
         }
      }

      this.state = State.RUNNING;
      this.plugin.setPvp(y.getBoolean("pvp"));
      if (this.task != null) {
         this.task.cancel();
      }

      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 20L, 20L);
      this.plugin.broadcast(this.plugin.tr("resume.done", "time", fmt(this.elapsed)));
      this.plugin.scoreboard().reset();
      return null;
   }

   private void readCounts(ConfigurationSection section, Map<UUID, Integer> into) {
      if (section != null) {
         for (String key : section.getKeys(false)) {
            into.put(UUID.fromString(key), section.getInt(key));
         }
      }
   }

   private static final class Away {
      final long sinceMs;
      final long limit;
      final Location loc;
      final List<ItemStack> loot;
      final boolean combat;
      final Set<Long> announced = new HashSet<>();

      Away(long sinceMs, long limit, Location loc, List<ItemStack> loot, boolean combat) {
         this.sinceMs = sinceMs;
         this.limit = limit;
         this.loc = loc;
         this.loot = loot;
         this.combat = combat;
      }
   }

   public enum State {
      IDLE,
      STARTING,
      RUNNING,
      ENDED;
   }
}
