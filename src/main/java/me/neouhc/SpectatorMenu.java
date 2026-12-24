package me.neouhc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** /spectate: heads of the alive players, with their teams; click one to teleport. */
public final class SpectatorMenu implements TabExecutor, Listener {
   private static final int PER_PAGE = 45;
   private final NeoUHC plugin;

   public SpectatorMenu(NeoUHC plugin) {
      this.plugin = plugin;
   }

   @Override
   public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
      if (!(sender instanceof Player p)) {
         this.plugin.msg(sender, "general.players-only");
      } else if (p.getGameMode() != GameMode.SPECTATOR) {
         this.plugin.msg(p, "spectate.only-spectators");
      } else {
         this.open(p, 0);
      }

      return true;
   }

   @Override
   public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
      return List.of();
   }

   private List<Player> targets() {
      List<Player> out = new ArrayList<>();

      for (Player p : Bukkit.getOnlinePlayers()) {
         if (p.getGameMode() != GameMode.SPECTATOR && !p.isDead()
               && (!this.plugin.game().isActive() || this.plugin.game().isAlive(p.getUniqueId()))) {
            out.add(p);
         }
      }

      out.sort(Comparator.comparing((Player p) -> this.teamName(p.getUniqueId())).thenComparing(Player::getName));
      return out;
   }

   private String teamName(UUID id) {
      TeamManager.UHCTeam team = this.plugin.teams().getTeam(id);
      return team == null ? "" : team.name();
   }

   private void open(Player viewer, int page) {
      List<Player> targets = this.targets();
      if (targets.isEmpty()) {
         this.plugin.msg(viewer, "spectate.nobody");
         return;
      }

      page = Math.max(0, Math.min(page, (targets.size() - 1) / PER_PAGE));
      Holder holder = new Holder(page);
      Inventory inv = Bukkit.createInventory(holder, 54, NeoUHC.color(this.plugin.tr("spectate.title")));
      holder.inventory = inv;

      for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < targets.size(); i++) {
         Player target = targets.get(page * PER_PAGE + i);
         holder.players.add(target.getUniqueId());
         inv.setItem(i, this.head(target));
      }

      if (page > 0) {
         inv.setItem(45, this.arrow("spectate.previous"));
      }

      if ((page + 1) * PER_PAGE < targets.size()) {
         inv.setItem(53, this.arrow("spectate.next"));
      }

      viewer.openInventory(inv);
   }

   private ItemStack head(Player target) {
      ItemStack item = new ItemStack(Material.PLAYER_HEAD);
      SkullMeta meta = (SkullMeta)item.getItemMeta();
      meta.setOwningPlayer(target);
      meta.setDisplayName(NeoUHC.color("&f" + target.getName()));
      List<String> lore = new ArrayList<>();
      lore.add(NeoUHC.color(this.plugin.tr("spectate.health", "hearts", String.valueOf((int)Math.ceil(target.getHealth())))));
      TeamManager.UHCTeam team = this.plugin.teams().getTeam(target.getUniqueId());
      if (team == null) {
         lore.add(NeoUHC.color(this.plugin.tr("spectate.no-team")));
      } else {
         lore.add(NeoUHC.color(this.plugin.tr("spectate.team", "team", team.name(), "color", this.plugin.teams().colorOf(team))));

         for (UUID id : team.members()) {
            String name = Bukkit.getOfflinePlayer(id).getName();
            boolean alive = this.plugin.game().isActive() ? this.plugin.game().isAlive(id) : Bukkit.getPlayer(id) != null;
            lore.add(NeoUHC.color(this.plugin.tr(alive ? "spectate.member-alive" : "spectate.member-dead", "player", name != null ? name : "???")));
         }
      }

      lore.add(NeoUHC.color(this.plugin.tr("spectate.click")));
      meta.setLore(lore);
      item.setItemMeta(meta);
      return item;
   }

   private ItemStack arrow(String key) {
      ItemStack item = new ItemStack(Material.ARROW);
      ItemMeta meta = item.getItemMeta();
      meta.setDisplayName(NeoUHC.color(this.plugin.tr(key)));
      item.setItemMeta(meta);
      return item;
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      if (e.getInventory().getHolder() instanceof Holder holder) {
         e.setCancelled(true);
         if (e.getWhoClicked() instanceof Player p && p.getGameMode() == GameMode.SPECTATOR && e.getClickedInventory() == e.getInventory()) {
            int slot = e.getSlot();
            if (slot >= 0 && slot < holder.players.size()) {
               Player target = Bukkit.getPlayer(holder.players.get(slot));
               p.closeInventory();
               if (target == null || target.getGameMode() == GameMode.SPECTATOR) {
                  this.plugin.msg(p, "spectate.gone");
               } else {
                  p.teleport(target.getLocation());
               }
            } else if (slot == 45 || slot == 53) {
               this.open(p, holder.page + (slot == 53 ? 1 : -1));
            }
         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Holder) {
         e.setCancelled(true);
      }
   }

   private static final class Holder implements InventoryHolder {
      private final int page;
      private final List<UUID> players = new ArrayList<>();
      private Inventory inventory;

      private Holder(int page) {
         this.page = page;
      }

      @Override
      public Inventory getInventory() {
         return this.inventory;
      }
   }
}
