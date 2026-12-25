package me.neouhc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.ClickEvent.Action;
import net.md_5.bungee.api.chat.hover.content.Content;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class TeamCommand implements TabExecutor {
   private static final List<String> SUBCOMMANDS = List.of(
      new String[]{"create", "invite", "accept", "leave", "disband", "leader", "list", "info", "i", "rename", "kick", "color", "chat"}
   );
   private final NeoUHC plugin;

   public TeamCommand(NeoUHC plugin) {
      this.plugin = plugin;
   }

   public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
      if (sender instanceof Player p) {
         if (cmd.getName().equalsIgnoreCase("tc")) {
            this.chat(p, args, 0);
            return true;
         }

         if (cmd.getName().equalsIgnoreCase("tl")) {
            this.teamLocations(p);
            return true;
         }

         if (args.length == 0) {
            this.help(p);
            return true;
         }

         TeamManager tm = this.plugin.teams();
         switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create":
               if (args.length < 2) {
                  this.plugin.msg(p, "team.usage-create");
                  return true;
               }

               String error1 = tm.create(p, args[1]);
               if (error1 != null) {
                  this.plugin.send(p, error1);
                  return true;
               }

               this.plugin.msg(p, "team.created", "team", args[1]);
               break;
            case "invite":
               if (args.length < 2) {
                  this.plugin.msg(p, "team.usage-invite");
                  return true;
               }

               Player target = Bukkit.getPlayerExact(args[1]);
               if (target == null) {
                  this.plugin.msg(p, "team.not-online");
                  return true;
               }

               String error2 = tm.invite(p, target);
               if (error2 != null) {
                  this.plugin.send(p, error2);
                  return true;
               }

               TeamManager.UHCTeam invited = tm.getTeam(p.getUniqueId());
               this.plugin.msg(p, "team.invite-sent", "player", target.getName());
               this.sendInvitation(target, p, invited.name());
               break;
            case "accept":
               String error3 = tm.accept(p, args.length >= 2 ? args[1] : null);
               if (error3 != null) {
                  this.plugin.send(p, error3);
                  return true;
               }

               this.plugin.msg(p, "team.joined", "team", tm.getTeam(p.getUniqueId()).name());
               break;
            case "leave":
               String error4 = tm.leave(p);
               if (error4 != null) {
                  this.plugin.send(p, error4);
                  return true;
               }

               this.plugin.msg(p, "team.left");
               break;
            case "disband":
               String disbandError = tm.disband(p);
               if (disbandError != null) {
                  this.plugin.send(p, disbandError);
                  return true;
               }

               break;
            case "leader":
               if (args.length < 2) {
                  this.plugin.msg(p, "team.leader-usage");
                  return true;
               }

               String leaderError = tm.transferLeader(p, args[1]);
               if (leaderError != null) {
                  this.plugin.send(p, leaderError);
               }
               break;
            case "list":
               this.list(p);
               break;
            case "info":
            case "i":
               TeamManager.UHCTeam team;
               if (args.length >= 2) {
                  team = tm.find(args[1]);
                  if (team == null) {
                     this.plugin.msg(p, "team.info-not-found", "team", args[1]);
                     return true;
                  }
               } else {
                  if (!args[0].equalsIgnoreCase("i")) {
                     this.infoList(p);
                     return true;
                  }

                  team = tm.getTeam(p.getUniqueId());
                  if (team == null) {
                     this.plugin.msg(p, "team.not-in-team");
                     return true;
                  }
               }

               this.info(p, team);
               return true;
            case "rename":
               if (args.length < 2) {
                  this.plugin.msg(p, "team.rename-usage");
                  return true;
               }

               String error5 = tm.rename(p, args[1]);
               if (error5 != null) {
                  this.plugin.send(p, error5);
               }
               break;
            case "kick":
               if (args.length < 2) {
                  this.plugin.msg(p, "team.kick-usage");
                  return true;
               }

               String error6 = tm.kick(p, args[1]);
               if (error6 != null) {
                  this.plugin.send(p, error6);
               }
               break;
            case "color":
               ColorMenu.open(this.plugin, p);
               return true;
            case "chat":
               this.chat(p, args, 1);
               break;
            default:
               this.help(p);
         }

         this.plugin.scoreboard().updateAll();
         return true;
      } else {
         this.plugin.msg(sender, "general.players-only");
         return true;
      }
   }

   private void sendInvitation(Player target, Player inviter, String teamName) {
      String text = this.plugin.tr("prefix") + this.plugin.tr("team.invite-received", "player", inviter.getName(), "team", teamName);
      TextComponent line = new TextComponent(TextComponent.fromLegacyText(NeoUHC.color(text)));
      TextComponent button = new TextComponent(TextComponent.fromLegacyText(NeoUHC.color(this.plugin.tr("team.invite-button"))));
      button.setClickEvent(new ClickEvent(Action.RUN_COMMAND, "/team accept " + teamName));
      button.setHoverEvent(
         new HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT, new Content[]{new Text(this.plugin.tr("team.invite-hover", "team", teamName))})
      );
      line.addExtra(button);
      line.addExtra(new TextComponent(TextComponent.fromLegacyText(NeoUHC.color(this.plugin.tr("team.invite-expires")))));
      target.spigot().sendMessage(line);
   }

   private void chat(Player p, String[] args, int from) {
      TeamManager tm = this.plugin.teams();
      if (tm.getTeam(p.getUniqueId()) == null) {
         this.plugin.msg(p, "team.not-in-team");
      } else if (args.length <= from) {
         boolean on = tm.toggleChat(p.getUniqueId());
         this.plugin.msg(p, on ? "team.chat-on" : "team.chat-off");
      } else {
         String message = String.join(" ", (CharSequence[])Arrays.copyOfRange(args, from, args.length));
         tm.sendTeamChat(p, message);
      }
   }

   private void list(Player p) {
      if (this.plugin.teams().all().isEmpty()) {
         this.plugin.msg(p, "team.list-none");
      } else {
         this.plugin.msg(p, "team.list-header");

         for (TeamManager.UHCTeam team : this.plugin.teams().all()) {
            this.plugin
               .msg(
                  p,
                  "team.list-entry",
                  "team",
                  team.name(),
                  "color",
                  this.plugin.teams().colorOf(team),
                  "count",
                  String.valueOf(team.members().size()),
                  "max",
                  String.valueOf(this.plugin.teams().maxSize())
               );
         }

         this.plugin.msg(p, "team.list-hint");
      }
   }

   private void info(Player p, TeamManager.UHCTeam team) {
      OfflinePlayer leader = Bukkit.getOfflinePlayer(team.leader());
      p.sendMessage(NeoUHC.color(this.plugin.tr("team.info-header", "team", team.name(), "color", this.plugin.teams().colorOf(team))));
      this.plugin.msg(p, "team.info-leader", "player", leader.getName() != null ? leader.getName() : "???");
      this.plugin.msg(p, "team.info-members", "count", String.valueOf(team.members().size()), "max", String.valueOf(this.plugin.teams().maxSize()));

      for (UUID id : team.members()) {
         OfflinePlayer op = Bukkit.getOfflinePlayer(id);
         String name = op.getName() != null ? op.getName() : "???";
         String tag = id.equals(team.leader()) ? this.plugin.tr("team.info-leader-tag") : "";
         p.sendMessage(NeoUHC.color(this.plugin.tr(op.isOnline() ? "team.info-member-online" : "team.info-member-offline", "player", name, "tag", tag)));
      }
   }

   private void infoList(Player p) {
      if (this.plugin.teams().all().isEmpty()) {
         this.plugin.msg(p, "team.list-none");
      } else {
         this.plugin.msg(p, "team.info-list-header");

         for (TeamManager.UHCTeam team : this.plugin.teams().all()) {
            String label = " " + this.plugin.teams().colorOf(team) + team.name() + " &7(" + team.members().size() + "/" + this.plugin.teams().maxSize() + ")";
            TextComponent line = new TextComponent(TextComponent.fromLegacyText(NeoUHC.color(label)));
            line.setClickEvent(new ClickEvent(Action.RUN_COMMAND, "/team info " + team.name()));
            StringBuilder hover = new StringBuilder(this.plugin.tr("team.info-hover-title"));

            for (UUID id : team.members()) {
               OfflinePlayer op = Bukkit.getOfflinePlayer(id);
               String name = op.getName() != null ? op.getName() : "???";
               hover.append('\n')
                  .append(
                     this.plugin
                        .tr(
                           op.isOnline() ? "team.info-member-online" : "team.info-member-offline",
                           "player",
                           name,
                           "tag",
                           id.equals(team.leader()) ? this.plugin.tr("team.info-leader-tag") : ""
                        )
                  );
            }

            line.setHoverEvent(
               new HoverEvent(
                  net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT, new Content[]{new Text(TextComponent.fromLegacyText(NeoUHC.color(hover.toString())))}
               )
            );
            p.spigot().sendMessage(line);
         }
      }
   }

   private void teamLocations(Player p) {
      TeamManager.UHCTeam team = this.plugin.teams().getTeam(p.getUniqueId());
      if (team == null) {
         this.plugin.msg(p, "team.not-in-team");
      } else {
         Location l = p.getLocation();
         String text = NeoUHC.color(
            this.plugin.tr("prefix")
               + this.plugin
                  .tr(
                     "team.tl-share",
                     "player",
                     p.getName(),
                     "team",
                     team.name(),
                     "color",
                     this.plugin.teams().colorOf(team),
                     "x",
                     String.valueOf(l.getBlockX()),
                     "y",
                     String.valueOf(l.getBlockY()),
                     "z",
                     String.valueOf(l.getBlockZ()),
                     "world",
                     l.getWorld() != null ? l.getWorld().getName() : "?"
                  )
         );

         for (UUID id : team.members()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
               member.sendMessage(text);
            }
         }
      }
   }

   private void help(Player p) {
      for (String line : this.plugin.lang().list("team.command-list")) {
         p.sendMessage(NeoUHC.color(line));
      }
   }

   private static List<String> filter(List<String> options, String prefix) {
      List<String> out = new ArrayList<>();

      for (String o : options) {
         if (o.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) {
            out.add(o);
         }
      }

      return out;
   }

   public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
      if (cmd.getName().equalsIgnoreCase("tc") || cmd.getName().equalsIgnoreCase("tl")) {
         return List.of();
      }

      if (args.length == 1) {
         return filter(SUBCOMMANDS, args[0]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("invite")) {
         List<String> names = new ArrayList<>();

         for (Player online : Bukkit.getOnlinePlayers()) {
            if (this.plugin.teams().getTeam(online.getUniqueId()) == null) {
               names.add(online.getName());
            }
         }

         return filter(names, args[1]);
      } else if (args.length == 2 && (args[0].equalsIgnoreCase("kick") || args[0].equalsIgnoreCase("leader")) && sender instanceof Player kp) {
         TeamManager.UHCTeam mine = this.plugin.teams().getTeam(kp.getUniqueId());
         List<String> names = new ArrayList<>();
         if (mine != null) {
            for (UUID id : mine.members()) {
               String n = Bukkit.getOfflinePlayer(id).getName();
               if (n != null && !id.equals(kp.getUniqueId())) {
                  names.add(n);
               }
            }
         }

         return filter(names, args[1]);
      } else if (args.length == 2 && (args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("i"))) {
         List<String> names = new ArrayList<>();

         for (TeamManager.UHCTeam team : this.plugin.teams().all()) {
            names.add(team.name());
         }

         return filter(names, args[1]);
      } else if (args.length == 2 && args[0].equalsIgnoreCase("accept") && sender instanceof Player p) {
         String pending = this.plugin.teams().pendingInviteTeam(p.getUniqueId());
         return pending == null ? List.of() : filter(List.of(pending), args[1]);
      } else {
         return List.of();
      }
   }
}
