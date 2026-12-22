package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Menu de inventario para elegir el color del nombre del equipo (/team color). */
public final class ColorMenu implements Listener {

    private static final String CODES = "0123456789abcdef";
    private static final Material[] ICONS = {
            Material.BLACK_CONCRETE, Material.BLUE_CONCRETE, Material.GREEN_CONCRETE, Material.CYAN_CONCRETE,
            Material.NETHER_WART_BLOCK, Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE,
            Material.LIGHT_GRAY_CONCRETE, Material.GRAY_CONCRETE, Material.LIGHT_BLUE_CONCRETE,
            Material.LIME_CONCRETE, Material.DIAMOND_BLOCK, Material.RED_CONCRETE, Material.PINK_CONCRETE,
            Material.YELLOW_CONCRETE, Material.WHITE_CONCRETE};
    private static final int FIRST_SLOT = 9;

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final UHCPlugin plugin;

    public ColorMenu(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    /** Abre el menu al jugador (solo el lider del equipo puede elegir). */
    public static void open(UHCPlugin plugin, Player p) {
        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        if (team == null) {
            plugin.msg(p, "team.not-in-team");
            return;
        }
        if (!team.leader().equals(p.getUniqueId())) {
            plugin.msg(p, "team.leader-only");
            return;
        }
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 36, UHCPlugin.color(plugin.tr("team.color-menu-title")));
        holder.inventory = inv;
        List<String> names = plugin.lang().list("team.color-names");
        for (int i = 0; i < CODES.length(); i++) {
            char code = CODES.charAt(i);
            String colorName = i < names.size() ? names.get(i) : String.valueOf(code);
            ItemStack item = new ItemStack(ICONS[i]);
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(UHCPlugin.color("&" + code + "&l" + colorName));
            meta.setLore(List.of(
                    UHCPlugin.color("&" + code + "[" + team.name() + "]"),
                    UHCPlugin.color(plugin.tr("team.color-menu-click"))));
            if (team.color() == code) {
                meta.setEnchantmentGlintOverride(true);
            }
            item.setItemMeta(meta);
            inv.setItem(FIRST_SLOT + i, item);
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        int index = e.getSlot() - FIRST_SLOT;
        if (index < 0 || index >= CODES.length()) {
            return;
        }
        char code = CODES.charAt(index);
        String error = plugin.teams().setColor(p, code);
        p.closeInventory();
        if (error != null) {
            plugin.send(p, error);
            return;
        }
        TeamManager.UHCTeam team = plugin.teams().getTeam(p.getUniqueId());
        plugin.teams().broadcast(team, plugin.tr("team.color-set", "color", "&" + code, "team", team.name()));
        plugin.scoreboard().updateAll();
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }
}
