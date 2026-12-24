package me.neouhc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Player head + compass = a tracker that tells where the closest enemy is. */
public final class Tracker implements Listener {
   private final NeoUHC plugin;
   private final NamespacedKey key;
   private final Map<UUID, Long> ready = new HashMap<>();

   public Tracker(NeoUHC plugin) {
      this.plugin = plugin;
      this.key = new NamespacedKey(plugin, "tracker");
   }

   public void registerRecipe() {
      if (this.plugin.getConfig().getBoolean("tracker.enabled", true)) {
         ItemStack item = new ItemStack(Material.COMPASS);
         ItemMeta meta = item.getItemMeta();
         meta.setDisplayName(NeoUHC.color(this.plugin.tr("tracker.name")));
         meta.setLore(List.of(NeoUHC.color(this.plugin.tr("tracker.lore"))));
         meta.getPersistentDataContainer().set(this.key, PersistentDataType.BYTE, (byte)1);
         item.setItemMeta(meta);
         ShapelessRecipe recipe = new ShapelessRecipe(this.key, item);
         recipe.addIngredient(Material.PLAYER_HEAD);
         recipe.addIngredient(Material.COMPASS);
         Bukkit.addRecipe(recipe);
      }
   }

   public void unregisterRecipe() {
      Bukkit.removeRecipe(this.key);
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent e) {
      if (this.plugin.getConfig().getBoolean("tracker.enabled", true)) {
         e.getPlayer().discoverRecipe(this.key);
      }
   }

   @EventHandler
   public void onUse(PlayerInteractEvent e) {
      if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
         return;
      }

      ItemStack item = e.getItem();
      if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()
            || !item.getItemMeta().getPersistentDataContainer().has(this.key, PersistentDataType.BYTE)) {
         return;
      }

      e.setUseItemInHand(Result.DENY);
      Player p = e.getPlayer();
      long now = System.currentTimeMillis();
      long left = this.ready.getOrDefault(p.getUniqueId(), 0L) - now;
      if (left > 0L) {
         this.plugin.msg(p, "tracker.cooldown", "seconds", String.valueOf((long)Math.ceil(left / 1000.0)));
         return;
      }

      Player nearest = null;
      double best = Double.MAX_VALUE;

      for (Player other : Bukkit.getOnlinePlayers()) {
         if (other.equals(p) || !other.getWorld().equals(p.getWorld()) || other.isDead()
               || other.getGameMode() == GameMode.SPECTATOR || other.getGameMode() == GameMode.CREATIVE
               || this.plugin.teams().sameTeam(p.getUniqueId(), other.getUniqueId())
               || this.plugin.game().isActive() && !this.plugin.game().isAlive(other.getUniqueId())) {
            continue;
         }

         double distance = other.getLocation().distanceSquared(p.getLocation());
         if (distance < best) {
            best = distance;
            nearest = other;
         }
      }

      if (nearest == null) {
         this.plugin.msg(p, "tracker.nobody");
         return;
      }

      this.ready.put(p.getUniqueId(), now + Math.max(0L, this.plugin.getConfig().getLong("tracker.cooldown-seconds", 30L)) * 1000L);
      this.report(p, nearest, Math.sqrt(best));
   }

   private void report(Player p, Player target, double distance) {
      Location from = p.getLocation();
      Location to = target.getLocation();
      double dx = to.getX() - from.getX();
      double dz = to.getZ() - from.getZ();
      String arrow = arrow(from.getYaw(), dx, dz);
      List<String> names = this.plugin.lang().list("tracker.directions");
      int heading = heading(dx, dz);
      String direction = heading < names.size() ? names.get(heading) : "";
      double dy = to.getY() - from.getY();
      String height = this.plugin.tr(dy > 3.0 ? "tracker.above" : dy < -3.0 ? "tracker.below" : "tracker.level",
            "blocks", String.valueOf(Math.round(Math.abs(dy))));
      TeamManager.UHCTeam team = this.plugin.teams().getTeam(target.getUniqueId());
      String teamTag = team == null ? "" : this.plugin.teams().colorOf(team) + "[" + team.name() + "]";
      String[] values = {"player", target.getName(), "team", teamTag, "x", String.valueOf(to.getBlockX()), "y", String.valueOf(to.getBlockY()),
            "z", String.valueOf(to.getBlockZ()), "distance", String.valueOf(Math.round(distance)), "arrow", arrow,
            "direction", direction, "height", height};

      for (String line : this.plugin.lang().list("tracker.report", values)) {
         p.sendMessage(NeoUHC.color(line));
      }

      p.spigot().sendMessage(ChatMessageType.ACTION_BAR,
            new TextComponent(TextComponent.fromLegacyText(NeoUHC.color(this.plugin.tr("tracker.actionbar", values)))));
      p.playSound(from, "block.note_block.pling", 1.0F, 1.6F);
      p.setCompassTarget(to);
   }

   /** Compass heading of the target: 0 = south, then clockwise in steps of 45 degrees. */
   static int heading(double dx, double dz) {
      return Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0), 8);
   }

   /** Arrow relative to where the player is looking. */
   static String arrow(float yaw, double dx, double dz) {
      String[] arrows = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};
      double turn = Math.toDegrees(Math.atan2(-dx, dz)) - yaw;
      return arrows[Math.floorMod((int)Math.round(turn / 45.0), 8)];
   }
}
