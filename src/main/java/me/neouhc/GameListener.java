package me.neouhc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

public final class GameListener implements Listener {
   private final NeoUHC plugin;
   private final Map<UUID, Long> lastDropLog = new HashMap();

   public GameListener(NeoUHC plugin) {
      this.plugin = plugin;
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent e) {
      Player joined = e.getPlayer();
      this.plugin.game().onJoin(joined);
      this.plugin.scoreboard().update(joined);
      if (joined.hasPermission("uhc.admin") && !this.plugin.game().isActive() && this.plugin.store().exists()) {
         this.plugin.msg(joined, "resume.available");
      }

      if (this.plugin.getConfig().getBoolean("join-message", true)) {
         for (String line : this.plugin.lang().list("join.welcome", "version", this.plugin.version())) {
            joined.sendMessage(NeoUHC.color(line));
         }
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      Player p = e.getPlayer();
      CombatLog.QuitResult result = this.plugin.combatLog().onQuit(p);
      this.plugin.game().onQuit(p, result.tagged() && !result.killed(), result.opponent());
      this.plugin.scoreboard().remove(p);
   }

   @EventHandler
   public void onDeath(PlayerDeathEvent e) {
      Player victim = e.getEntity();
      ItemStack head = this.plugin.createHead(victim.getName(), victim.getPlayerProfile());
      List<ItemStack> loot = new ArrayList(e.getDrops());
      e.getDrops().clear();
      this.plugin.timeBomb().spawn(victim, loot, head, this.plugin.getConfig().getBoolean("scenarios.timebomb", true));
      if (this.plugin.getConfig().getBoolean("death-lightning", true) && victim.getLocation().getWorld() != null) {
         victim.getLocation().getWorld().strikeLightningEffect(victim.getLocation());
      }

      this.plugin.addDeath(victim.getUniqueId());
      Player killer = victim.getKiller();
      if (killer != null && !killer.equals(victim)) {
         this.plugin.addKill(killer.getUniqueId());
      }

      if (this.plugin.getConfig().getBoolean("death-coordinates", true)) {
         Location l = victim.getLocation();
         String msg = e.getDeathMessage();
         if (msg != null) {
            e.setDeathMessage(
               msg
                  + NeoUHC.color(
                     this.plugin
                        .tr("death.coordinates", "x", String.valueOf(l.getBlockX()), "y", String.valueOf(l.getBlockY()), "z", String.valueOf(l.getBlockZ()))
                  )
            );
         }
      }

      this.plugin.game().onDeath(victim);
      this.plugin.scoreboard().updateAll();
   }

   @EventHandler
   public void onRespawn(PlayerRespawnEvent e) {
      this.plugin.game().onRespawn(e);
   }

   @EventHandler(ignoreCancelled = true)
   public void onAnyDamage(EntityDamageEvent e) {
      if (e.getEntity() instanceof Player victim) {
         if (this.plugin.game().isStarting()) {
            e.setCancelled(true);
         } else if (this.plugin.game().isProtected(victim.getUniqueId())) {
            // /kill and the void still work during the initial protection
            DamageCause cause = e.getCause();
            if (cause != DamageCause.KILL && cause != DamageCause.VOID) {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler
   public void onMove(PlayerMoveEvent e) {
      Player p = e.getPlayer();
      if (this.plugin.game().isFrozen(p.getUniqueId())) {
         Location from = e.getFrom();
         Location to = e.getTo();
         if (to != null) {
            if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
               e.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch()));
            }
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void onDamage(EntityDamageByEntityEvent e) {
      if (!this.plugin.getConfig().getBoolean("friendly-fire", false)) {
         if (e.getEntity() instanceof Player victim) {
            Player var8 = null;
            if (e.getDamager() instanceof Player direct) {
               var8 = direct;
            } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
               var8 = shooter;
            }

            if (var8 != null && !var8.equals(victim)) {
               if (this.plugin.teams().sameTeam(var8.getUniqueId(), victim.getUniqueId())) {
                  e.setCancelled(true);
               }
            }
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void onChat(AsyncPlayerChatEvent e) {
      Player p = e.getPlayer();
      if (this.plugin.teams().inChatMode(p.getUniqueId())) {
         e.setCancelled(true);
         String message = e.getMessage();
         this.plugin.getServer().getScheduler().runTask(this.plugin, () -> this.plugin.teams().sendTeamChat(p, message));
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onChatFormat(AsyncPlayerChatEvent e) {
      if (this.plugin.getConfig().getBoolean("chat-team-prefix", true)) {
         TeamManager.UHCTeam team = this.plugin.teams().getTeam(e.getPlayer().getUniqueId());
         if (team != null) {
            String prefix = NeoUHC.color(this.plugin.tr("chat.team-prefix", "team", team.name(), "color", this.plugin.teams().colorOf(team)))
               .replace("%", "%%");
            e.setFormat(prefix + e.getFormat());
         }
      }
   }

   @EventHandler(priority = EventPriority.MONITOR)
   public void onDropDiagnostic(PlayerDropItemEvent e) {
      if (e.isCancelled()) {
         Player p = e.getPlayer();
         long now = System.currentTimeMillis();
         Long last = (Long)this.lastDropLog.get(p.getUniqueId());
         if (last == null || now - last >= 10000L) {
            this.lastDropLog.put(p.getUniqueId(), now);
            this.plugin
               .getLogger()
               .warning(
                  "Dropping an item was cancelled for " + p.getName() + " (gamemode " + p.getGameMode() + ") by ANOTHER plugin or protection, not by NeoUHC."
               );
         }
      }
   }
}
