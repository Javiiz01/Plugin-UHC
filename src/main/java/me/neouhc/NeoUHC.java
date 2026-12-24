package me.neouhc;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerProfile;

public final class NeoUHC extends JavaPlugin {
   private final Map<UUID, Integer> kills = new HashMap<>();
   private final Map<UUID, Integer> deaths = new HashMap<>();
   private Lang lang;
   private GameStore store;
   private Celebration celebration;
   private Tracker tracker;
   private TeamManager teams;
   private UHCScoreboard scoreboard;
   private GameManager game;
   private TimeBomb timeBomb;
   private CombatLog combatLog;
   private NamespacedKey goldenHeadKey;
   private boolean pvp;
   private Boolean regenOverride;

   public void onEnable() {
      this.saveDefaultConfig();
      this.lang = new Lang(this);
      this.goldenHeadKey = new NamespacedKey(this, "golden_head");
      this.teams = new TeamManager(this);
      this.setPvp(this.getConfig().getBoolean("pvp-default", false));
      this.store = new GameStore(this);
      this.celebration = new Celebration(this);
      this.game = new GameManager(this);
      this.game.startAwayTask();
      this.timeBomb = new TimeBomb(this);
      this.scoreboard = new UHCScoreboard(this);
      this.registerGoldenHeadRecipe();
      this.getServer().getPluginManager().registerEvents(new GameListener(this), this);
      this.getServer().getPluginManager().registerEvents(new ScenarioListener(this), this);
      this.combatLog = new CombatLog(this);
      this.getServer().getPluginManager().registerEvents(this.combatLog, this);
      this.combatLog.start();
      this.getServer().getPluginManager().registerEvents(new ColorMenu(this), this);
      this.getServer().getPluginManager().registerEvents(this.celebration, this);
      this.tracker = new Tracker(this);
      this.tracker.registerRecipe();
      this.getServer().getPluginManager().registerEvents(this.tracker, this);
      SpectatorMenu spectatorMenu = new SpectatorMenu(this);
      this.getServer().getPluginManager().registerEvents(spectatorMenu, this);
      this.bind("spectate", spectatorMenu);
      if (this.store.exists()) {
         this.getLogger().warning("There is a saved game. Use /uhc resume to continue it.");
      }

      TeamCommand teamCommand = new TeamCommand(this);
      this.bind("uhc", new UHCCommand(this));
      this.bind("team", teamCommand);
      this.bind("tc", teamCommand);
      this.bind("tl", teamCommand);
      this.bind("leaderboard", new LeaderboardCommand(this));
      this.scoreboard.start();
      String version = this.getDescription().getVersion();
      this.getLogger().info("==============================================");
      this.getLogger().info(" NeoUHC v" + version + " enabled");
      this.getLogger().info(" Language: " + this.getConfig().getString("language", "en") + " | Server: " + this.getServer().getBukkitVersion());
      this.getLogger().info("==============================================");
   }

   public void onDisable() {
      if (this.game != null) {
         this.game.shutdown();
      }

      if (this.scoreboard != null) {
         this.scoreboard.stop();
      }

      if (this.celebration != null) {
         this.celebration.stop();
      }

      if (this.tracker != null) {
         this.tracker.unregisterRecipe();
      }

      if (this.timeBomb != null) {
         this.timeBomb.shutdown();
      }

      if (this.combatLog != null) {
         this.combatLog.shutdown();
      }

      this.getLogger().info("NeoUHC v" + this.getDescription().getVersion() + " disabled");
      if (this.goldenHeadKey != null) {
         Bukkit.removeRecipe(this.goldenHeadKey);
      }
   }

   private void bind(String name, TabExecutor handler) {
      PluginCommand command = this.getCommand(name);
      if (command != null) {
         command.setExecutor(handler);
         command.setTabCompleter(handler);
      }
   }

   public void reloadAll() {
      this.reloadConfig();
      this.lang.reload();
      this.scoreboard.stop();
      this.scoreboard.start();
      this.scoreboard.updateAll();
   }

   public static String color(String text) {
      return ChatColor.translateAlternateColorCodes('&', text);
   }

   public Lang lang() {
      return this.lang;
   }

   public String tr(String key, String... kv) {
      return this.lang.get(key, kv);
   }

   public void send(CommandSender sender, String text) {
      sender.sendMessage(color(this.lang.get("prefix") + text));
   }

   public void msg(CommandSender sender, String key, String... kv) {
      this.send(sender, this.lang.get(key, kv));
   }

   public void broadcast(String text) {
      Bukkit.broadcastMessage(color(this.lang.get("prefix") + text));
   }

   public void playSound(String key) {
      String name = this.getConfig().getString("sounds." + key, "");
      if (name != null && !name.isBlank() && !name.equalsIgnoreCase("none")) {
         for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), name, 1.0F, 1.0F);
         }
      }
   }

   public void broadcastTitle(String title, String subtitle) {
      for (Player p : Bukkit.getOnlinePlayers()) {
         p.sendTitle(color(title), color(subtitle), 5, 50, 10);
      }
   }

   public TeamManager teams() {
      return this.teams;
   }

   public UHCScoreboard scoreboard() {
      return this.scoreboard;
   }

   public GameManager game() {
      return this.game;
   }

   public TimeBomb timeBomb() {
      return this.timeBomb;
   }

   public CombatLog combatLog() {
      return this.combatLog;
   }

   public String version() {
      return this.getDescription().getVersion();
   }

   public NamespacedKey goldenHeadKey() {
      return this.goldenHeadKey;
   }

   public boolean isPvp() {
      return this.pvp;
   }

   public void setPvp(boolean enabled) {
      this.pvp = enabled;

      for (World world : Bukkit.getWorlds()) {
         world.setPVP(enabled);
      }
   }

   public void announcePvp(boolean enabled) {
      this.setPvp(enabled);
      if (enabled) {
         this.broadcast(this.tr("pvp.enabled-chat"));
         this.broadcastTitle(this.tr("pvp.enabled-title"), this.tr("pvp.enabled-subtitle"));
      } else {
         this.broadcast(this.tr("pvp.disabled-chat"));
         this.broadcastTitle(this.tr("pvp.disabled-title"), this.tr("pvp.disabled-subtitle"));
      }

      this.playSound(enabled ? "pvp-enabled" : "pvp-disabled");
      this.scoreboard.updateAll();
   }

   public void setRegenOverride(Boolean value) {
      this.regenOverride = value;
   }

   public Boolean getRegenOverride() {
      return this.regenOverride;
   }

   public boolean naturalRegenAllowed() {
      return this.regenOverride != null ? this.regenOverride : !this.getConfig().getBoolean("game.disable-natural-regen", true) || !this.game.isActive();
   }

   public int getKills(UUID id) {
      return (Integer)this.kills.getOrDefault(id, 0);
   }

   public void addKill(UUID id) {
      this.kills.merge(id, 1, Integer::sum);
   }

   public void resetKills() {
      this.kills.clear();
      this.deaths.clear();
   }

   public int getDeaths(UUID id) {
      return (Integer)this.deaths.getOrDefault(id, 0);
   }

   public void addDeath(UUID id) {
      this.deaths.merge(id, 1, Integer::sum);
   }

   public Map<UUID, Integer> killsMap() {
      return Collections.unmodifiableMap(this.kills);
   }

   public Map<UUID, Integer> deathsMap() {
      return Collections.unmodifiableMap(this.deaths);
   }

   public ItemStack createHead(String playerName, PlayerProfile profile) {
      ItemStack head = new ItemStack(Material.PLAYER_HEAD);
      SkullMeta meta = (SkullMeta)head.getItemMeta();
      if (profile != null) {
         meta.setOwnerProfile(profile);
      }

      meta.setDisplayName(ChatColor.RESET + color(this.tr("head.name", "player", playerName)));
      meta.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ADDITIONAL_TOOLTIP});
      head.setItemMeta(meta);
      return head;
   }

   Map<UUID, Integer> kills() {
      return this.kills;
   }

   Map<UUID, Integer> deaths() {
      return this.deaths;
   }

   public GameStore store() {
      return this.store;
   }

   public Celebration celebration() {
      return this.celebration;
   }

   public void resetTeams() {
      this.teams.clear();
   }

   public ItemStack createGoldenHead() {
      ItemStack item = new ItemStack(Material.GOLDEN_APPLE);
      ItemMeta meta = item.getItemMeta();
      meta.setDisplayName(color(this.tr("golden-head.name")));
      meta.setLore(List.of(color(this.tr("golden-head.lore"))));
      meta.getPersistentDataContainer().set(this.goldenHeadKey, PersistentDataType.BYTE, (byte)1);
      item.setItemMeta(meta);
      return item;
   }

   private void registerGoldenHeadRecipe() {
      if (this.getConfig().getBoolean("golden-head.enabled", true)) {
         ShapedRecipe recipe = new ShapedRecipe(this.goldenHeadKey, this.createGoldenHead());
         recipe.shape(new String[]{"GGG", "GHG", "GGG"});
         recipe.setIngredient('G', Material.GOLD_INGOT);
         recipe.setIngredient('H', Material.PLAYER_HEAD);
         Bukkit.addRecipe(recipe);
      }
   }
}
