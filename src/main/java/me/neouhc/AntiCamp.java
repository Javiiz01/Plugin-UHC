package me.neouhc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Reveals where a team is when none of its members leaves the same area for too long. */
public final class AntiCamp {
   private final NeoUHC plugin;
   private final Map<String, Watch> watches = new HashMap<>();

   public AntiCamp(NeoUHC plugin) {
      this.plugin = plugin;
   }

   public void reset() {
      this.watches.clear();
   }

   /** Called once per second while the game runs. */
   public void tick(Set<UUID> alive) {
      if (!this.plugin.getConfig().getBoolean("anti-camp.enabled", true)
            || this.plugin.getConfig().getBoolean("anti-camp.only-with-pvp", true) && !this.plugin.isPvp()) {
         this.watches.clear();
         return;
      }

      Map<String, List<Player>> groups = new HashMap<>();

      for (UUID id : alive) {
         Player p = Bukkit.getPlayer(id);
         if (p != null && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR) {
            groups.computeIfAbsent(this.plugin.game().teamKey(id), k -> new ArrayList<>()).add(p);
         }
      }

      this.watches.keySet().retainAll(groups.keySet());
      if (groups.size() < 2) {
         return;
      }

      long limit = Math.max(30L, this.plugin.getConfig().getLong("anti-camp.seconds", 300L));
      long warning = this.plugin.getConfig().getLong("anti-camp.warning-seconds", 60L);
      double radius = Math.max(1.0, this.plugin.getConfig().getDouble("anti-camp.radius", 30.0));
      groups.forEach((key, members) -> {
         Watch watch = this.watches.computeIfAbsent(key, k -> new Watch());

         for (Player p : members) {
            Location anchor = watch.anchors.get(p.getUniqueId());
            Location now = p.getLocation();
            if (anchor != null && (!now.getWorld().equals(anchor.getWorld())
                  || Math.hypot(now.getX() - anchor.getX(), now.getZ() - anchor.getZ()) > radius)) {
               // Someone moved away: the whole team starts again
               watch.anchors.clear();
               watch.seconds = 0L;
               break;
            }
         }

         for (Player p : members) {
            watch.anchors.putIfAbsent(p.getUniqueId(), p.getLocation());
         }

         watch.seconds++;
         if (warning > 0L && watch.seconds == limit - warning) {
            for (Player p : members) {
               this.plugin.msg(p, "anti-camp.warning", "time", GameManager.human(warning));
            }
         }

         if (watch.seconds >= limit) {
            watch.seconds = 0L;
            this.reveal(members);
         }
      });
   }

   private void reveal(List<Player> members) {
      for (Player p : members) {
         TeamManager.UHCTeam team = this.plugin.teams().getTeam(p.getUniqueId());
         Location l = p.getLocation();
         this.plugin.broadcast(this.plugin.tr("anti-camp.reveal",
               "player", p.getName(),
               "team", team == null ? "-" : team.name(),
               "x", String.valueOf(l.getBlockX()),
               "y", String.valueOf(l.getBlockY()),
               "z", String.valueOf(l.getBlockZ()),
               "world", l.getWorld().getName()));
      }
   }

   private static final class Watch {
      private final Map<UUID, Location> anchors = new HashMap<>();
      private long seconds;
   }
}
