package me.neouhc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.scheduler.BukkitTask;

public final class CombatLog implements Listener {
   private final NeoUHC plugin;
   private final Map<UUID, Long> until = new HashMap();
   private final Map<UUID, UUID> opponent = new HashMap();
   private final Map<UUID, Long> lastWarning = new HashMap();
   private BukkitTask task;

   public CombatLog(NeoUHC plugin) {
      this.plugin = plugin;
   }

   public void start() {
      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 20L, 20L);
   }

   public void shutdown() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.until.clear();
      this.opponent.clear();
   }

   private boolean enabled() {
      return this.plugin.getConfig().getBoolean("combat-log.enabled", true);
   }

   private boolean oneVsOne() {
      return this.plugin.getConfig().getBoolean("combat-log.one-vs-one.enabled", false);
   }

   private long seconds() {
      return Math.max(1L, this.plugin.getConfig().getLong("combat-log.seconds", 30L));
   }

   public void clear() {
      this.until.clear();
      this.opponent.clear();
      this.lastWarning.clear();
   }

   public boolean inCombat(UUID id) {
      Long t = (Long)this.until.get(id);
      return t != null && t > System.currentTimeMillis();
   }

   private static Player attackerOf(EntityDamageByEntityEvent e) {
      if (e.getDamager() instanceof Player direct) {
         return direct;
      } else {
         return e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter ? shooter : null;
      }
   }

   private boolean partnerOk(Player p, Player other) {
      if (!this.inCombat(p.getUniqueId())) {
         return true;
      }

      UUID opp = (UUID)this.opponent.get(p.getUniqueId());
      return opp != null && !opp.equals(other.getUniqueId())
         ? this.plugin.getConfig().getBoolean("combat-log.one-vs-one.allow-opponent-team", true) && this.plugin.teams().sameTeam(opp, other.getUniqueId())
         : true;
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onThirdParty(EntityDamageByEntityEvent e) {
      if (this.enabled() && this.oneVsOne() && e.getEntity() instanceof Player victim) {
         Player attacker = attackerOf(e);
         if (attacker != null && !attacker.equals(victim)) {
            if (!this.partnerOk(attacker, victim) || !this.partnerOk(victim, attacker)) {
               e.setCancelled(true);
               long now = System.currentTimeMillis();
               Long last = (Long)this.lastWarning.get(attacker.getUniqueId());
               if (last == null || now - last >= 1000L) {
                  this.lastWarning.put(attacker.getUniqueId(), now);
                  this.plugin.msg(attacker, "combat.third-party");
               }
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onHit(EntityDamageByEntityEvent e) {
      if (this.enabled() && e.getEntity() instanceof Player victim) {
         Player attacker = attackerOf(e);
         if (attacker != null && !attacker.equals(victim)) {
            if (!this.plugin.teams().sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
               this.tag(attacker, victim);
            }
         }
      }
   }

   private void tag(Player a, Player b) {
      long expire = System.currentTimeMillis() + this.seconds() * 1000L;
      boolean aNew = !this.inCombat(a.getUniqueId());
      boolean bNew = !this.inCombat(b.getUniqueId());
      this.until.put(a.getUniqueId(), expire);
      this.until.put(b.getUniqueId(), expire);
      this.opponent.put(a.getUniqueId(), b.getUniqueId());
      this.opponent.put(b.getUniqueId(), a.getUniqueId());
      if (aNew) {
         this.plugin.msg(a, "combat.enter", "seconds", String.valueOf(this.seconds()));
      }

      if (bNew) {
         this.plugin.msg(b, "combat.enter", "seconds", String.valueOf(this.seconds()));
      }
   }

   private void tick() {
      if (!this.enabled()) {
         this.until.clear();
         this.opponent.clear();
      } else {
         long now = System.currentTimeMillis();
         boolean actionbar = this.plugin.getConfig().getBoolean("combat-log.actionbar", true);

         for (Entry<UUID, Long> en : new ArrayList<Entry<UUID, Long>>(this.until.entrySet())) {
            UUID id = (UUID)en.getKey();
            Player p = Bukkit.getPlayer(id);
            if ((Long)en.getValue() <= now) {
               this.until.remove(id);
               this.opponent.remove(id);
               if (p != null) {
                  this.plugin.msg(p, "combat.leave");
               }
            } else if (p != null && actionbar) {
               int left = (int)Math.ceil(((Long)en.getValue() - now) / 1000.0);
               String text = NeoUHC.color(this.plugin.tr("combat.actionbar", "seconds", String.valueOf(left)));
               p.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(TextComponent.fromLegacyText(text)));
            }
         }
      }
   }

   public CombatLog.QuitResult onQuit(Player p) {
      UUID id = p.getUniqueId();
      boolean tagged = this.enabled() && this.inCombat(id);
      UUID oppId = (UUID)this.opponent.get(id);
      this.until.remove(id);
      this.opponent.remove(id);
      if (!tagged) {
         return new CombatLog.QuitResult(false, null, false);
      }

      String oppName = oppId != null ? Bukkit.getOfflinePlayer(oppId).getName() : null;
      if (oppName == null) {
         oppName = "?";
      }

      if (this.plugin.getConfig().getBoolean("combat-log.kill-on-quit", false) && !p.isDead()) {
         this.plugin.broadcast(this.plugin.tr("combat.logout", "player", p.getName()));
         p.setHealth(0.0);
         return new CombatLog.QuitResult(true, oppName, true);
      } else {
         return new CombatLog.QuitResult(true, oppName, false);
      }
   }

   @EventHandler(priority = EventPriority.MONITOR)
   public void onDeath(PlayerDeathEvent e) {
      UUID dead = e.getEntity().getUniqueId();
      this.until.remove(dead);
      this.opponent.remove(dead);

      // Whoever was fighting the dead player KEEPS the combat timer; they are only
      // released from the 1v1 link so they can be attacked by someone else.
      this.opponent.values().removeIf(dead::equals);
   }

   public record QuitResult(boolean tagged, String opponent, boolean killed) {
   }
}
