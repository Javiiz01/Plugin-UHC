package me.neouhc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

public final class LeaderboardCommand implements TabExecutor {
   private static final int TOP = 10;
   private final NeoUHC plugin;

   public LeaderboardCommand(NeoUHC plugin) {
      this.plugin = plugin;
   }

   private List<LeaderboardCommand.Row> rows() {
      Set<UUID> ids = new HashSet<>(this.plugin.killsMap().keySet());
      ids.addAll(this.plugin.deathsMap().keySet());
      List<LeaderboardCommand.Row> rows = new ArrayList<>();

      for (UUID id : ids) {
         String name = Bukkit.getOfflinePlayer(id).getName();
         int kills = this.plugin.getKills(id);
         int deaths = this.plugin.getDeaths(id);
         rows.add(new LeaderboardCommand.Row(name != null ? name : "???", kills, deaths, (double)kills / Math.max(1, deaths)));
      }

      return rows;
   }

   public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
      String type = args.length >= 1 ? args[0].toLowerCase(Locale.ROOT) : "kills";
      List<LeaderboardCommand.Row> rows = this.rows();
      if (!type.equals("kills")) {
         this.plugin.msg(sender, "leaderboard.kills-usage");
         return true;
      }

      rows.sort((a, b) -> b.kills() != a.kills() ? Integer.compare(b.kills(), a.kills()) : Double.compare(b.kdr(), a.kdr()));
      sender.sendMessage(NeoUHC.color(this.plugin.tr("leaderboard.kills-title")));
      if (rows.isEmpty()) {
         sender.sendMessage(NeoUHC.color(this.plugin.tr("leaderboard.empty")));
         return true;
      }

      int pos = 1;

      for (LeaderboardCommand.Row r : rows) {
         if (pos > 10) {
            break;
         }

         sender.sendMessage(
            NeoUHC.color(
               this.plugin
                  .tr(
                     "leaderboard.kills-entry",
                     "pos",
                     String.valueOf(pos),
                     "player",
                     r.name(),
                     "kills",
                     String.valueOf(r.kills()),
                     "kdr",
                     String.format(Locale.US, "%.2f", new Object[]{r.kdr()})
                  )
            )
         );
         pos++;
      }

      return true;
   }

   public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
      if (args.length == 1) {
         List<String> out = new ArrayList<>();

         for (String o : List.of("kills")) {
            if (o.startsWith(args[0].toLowerCase(Locale.ROOT))) {
               out.add(o);
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   private record Row(String name, int kills, int deaths, double kdr) {
   }
}
