package me.uhccore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.concurrent.ThreadLocalRandom;

public final class GameListener implements Listener {

    private final UHCPlugin plugin;

    public GameListener(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.scoreboard().update(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.scoreboard().remove(e.getPlayer());
    }

    /** Cabeza con la skin del jugador + conteo de kills. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getPlayer();

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        // El perfil del jugador online incluye sus texturas (skin actual, tambien las personalizadas).
        meta.setPlayerProfile(victim.getPlayerProfile());
        meta.displayName(Component.text("Cabeza de " + victim.getName())
                .decoration(TextDecoration.ITALIC, false));
        head.setItemMeta(meta);
        victim.getWorld().dropItemNaturally(victim.getLocation(), head);

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            plugin.addKill(killer.getUniqueId());
        }
        plugin.scoreboard().updateAll();
    }

    /** Evita danio entre companeros si friendly-fire esta en false. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (plugin.getConfig().getBoolean("friendly-fire", false)) {
            return;
        }
        if (!(e.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (e.getDamager() instanceof Player direct) {
            attacker = direct;
        } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (plugin.teams().sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    /** Hojas rotas por un jugador: drops extra (no con tijeras). */
    @EventHandler(ignoreCancelled = true)
    public void onLeafBreak(BlockBreakEvent e) {
        Block block = e.getBlock();
        if (!Tag.LEAVES.isTagged(block.getType())) {
            return;
        }
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) {
            return;
        }
        if (p.getInventory().getItemInMainHand().getType() == Material.SHEARS) {
            return;
        }
        extraLeafDrops(block);
    }

    /** Hojas que decaen solas al talar el arbol. */
    @EventHandler(ignoreCancelled = true)
    public void onLeafDecay(LeavesDecayEvent e) {
        extraLeafDrops(e.getBlock());
    }

    private void extraLeafDrops(Block block) {
        double golden = plugin.getConfig().getDouble("drops.golden-apple-chance", 0.02);
        double apple = plugin.getConfig().getDouble("drops.apple-chance", 0.05);
        World world = block.getWorld();
        Location loc = block.getLocation().add(0.5, 0.5, 0.5);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (r.nextDouble() < golden) {
            world.dropItemNaturally(loc, new ItemStack(Material.GOLDEN_APPLE));
        }
        if (r.nextDouble() < apple) {
            world.dropItemNaturally(loc, new ItemStack(Material.APPLE));
        }
    }
}
