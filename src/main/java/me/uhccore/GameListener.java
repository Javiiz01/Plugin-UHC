package me.uhccore;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

public final class GameListener implements Listener {

    private final UHCPlugin plugin;

    public GameListener(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.game().onJoin(e.getPlayer());
        plugin.scoreboard().update(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.game().onQuit(e.getPlayer());
        plugin.scoreboard().remove(e.getPlayer());
    }

    /** Cabeza con skin, kills, coordenadas, TimeBomb y control de la partida. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        // El perfil del jugador online incluye sus texturas (skin actual, tambien las personalizadas).
        meta.setOwnerProfile(victim.getPlayerProfile());
        meta.setDisplayName(ChatColor.RESET + UHCPlugin.color(plugin.tr("head.name", "player", victim.getName())));
        head.setItemMeta(meta);

        if (plugin.getConfig().getBoolean("scenarios.timebomb", false)) {
            List<ItemStack> loot = new ArrayList<>(e.getDrops());
            loot.add(head);
            e.getDrops().clear();
            plugin.timeBomb().spawn(victim, loot);
        } else {
            victim.getWorld().dropItemNaturally(victim.getLocation(), head);
        }

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            plugin.addKill(killer.getUniqueId());
        }

        if (plugin.getConfig().getBoolean("death-coordinates", true)) {
            Location l = victim.getLocation();
            String msg = e.getDeathMessage();
            if (msg != null) {
                e.setDeathMessage(msg + UHCPlugin.color(plugin.tr("death.coordinates",
                        "x", String.valueOf(l.getBlockX()),
                        "y", String.valueOf(l.getBlockY()),
                        "z", String.valueOf(l.getBlockZ()))));
            }
        }

        plugin.game().onDeath(victim);
        plugin.scoreboard().updateAll();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        plugin.game().onRespawn(e);
    }

    /** Nadie recibe danio durante la cuenta atras. */
    @EventHandler(ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent e) {
        if (plugin.game().isStarting() && e.getEntity() instanceof Player) {
            e.setCancelled(true);
        }
    }

    /** Congela a los jugadores durante la cuenta atras (pueden mirar a su alrededor). */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!plugin.game().isFrozen(p.getUniqueId())) {
            return;
        }
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) {
            return;
        }
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            e.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(),
                    to.getYaw(), to.getPitch()));
        }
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

    /** Chat de equipo (modo activado con /tc). */
    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        if (!plugin.teams().inChatMode(p.getUniqueId())) {
            return;
        }
        e.setCancelled(true);
        String message = e.getMessage();
        plugin.getServer().getScheduler().runTask(plugin, () -> plugin.teams().sendTeamChat(p, message));
    }
}
