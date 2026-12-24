package me.neouhc;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Fireworks for the surviving winners. */
public final class Celebration implements Listener {
   private final NeoUHC plugin;
   private final NamespacedKey key;
   private BukkitTask task;
   private int round;

   public Celebration(NeoUHC plugin) {
      this.plugin = plugin;
      this.key = new NamespacedKey(plugin, "victory_firework");
   }

   public void start(List<UUID> winners) {
      this.stop();
      if (this.plugin.getConfig().getBoolean("victory-fireworks.enabled", true)) {
         int rounds = Math.max(1, this.plugin.getConfig().getInt("victory-fireworks.rounds", 8));
         this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, () -> {
            for (UUID id : winners) {
               Player p = Bukkit.getPlayer(id);
               if (p != null && !p.isDead()) {
                  this.launch(p);
               }
            }

            if (++this.round >= rounds) {
               this.stop();
            }
         }, 10L, 15L);
      }
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.round = 0;
   }

   private void launch(Player p) {
      Firework firework = p.getWorld().spawn(p.getLocation(), Firework.class);
      FireworkMeta meta = firework.getFireworkMeta();
      meta.addEffect(FireworkEffect.builder()
            .with(this.round % 2 == 0 ? FireworkEffect.Type.BALL_LARGE : FireworkEffect.Type.STAR)
            .withColor(Color.ORANGE, Color.YELLOW)
            .withFade(Color.WHITE)
            .flicker(true)
            .trail(true)
            .build());
      meta.setPower(1);
      firework.setFireworkMeta(meta);
      firework.getPersistentDataContainer().set(this.key, PersistentDataType.BYTE, (byte)1);
   }

   /** Victory fireworks never hurt anyone. */
   @EventHandler(priority = EventPriority.LOWEST)
   public void onDamage(EntityDamageByEntityEvent e) {
      if (e.getDamager() instanceof Firework firework && firework.getPersistentDataContainer().has(this.key, PersistentDataType.BYTE)) {
         e.setCancelled(true);
      }
   }
}
