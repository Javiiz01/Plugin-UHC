package me.neouhc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
      Location l = nearest.getLocation();
      this.plugin.msg(p, "tracker.found", "player", nearest.getName(), "x", String.valueOf(l.getBlockX()), "y", String.valueOf(l.getBlockY()),
            "z", String.valueOf(l.getBlockZ()), "distance", String.valueOf(Math.round(Math.sqrt(best))));
      p.setCompassTarget(l);
   }
}
