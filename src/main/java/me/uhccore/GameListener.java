package me.uhccore;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class GameListener implements Listener {

    private final UHCPlugin plugin;
    private final Map<UUID, Long> lastDropLog = new HashMap<>();

    public GameListener(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player joined = e.getPlayer();
        plugin.game().onJoin(joined);
        plugin.scoreboard().update(joined);
        if (plugin.getConfig().getBoolean("join-message", true)) {
            for (String line : plugin.lang().list("join.message", "version", plugin.version())) {
                joined.sendMessage(UHCPlugin.color(line));
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        CombatLog.QuitResult result = plugin.combatLog().onQuit(p);
        plugin.game().onQuit(p, result.tagged() && !result.killed(), result.opponent());
        plugin.scoreboard().remove(p);
    }

    /** Cabeza con skin, kills, coordenadas, TimeBomb y control de la partida. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();

        ItemStack head = plugin.createHead(victim.getName(), victim.getPlayerProfile());

        // Siempre se deja un cofre con el botin y la cabeza sobre una valla; con TimeBomb ademas explota.
        List<ItemStack> loot = new ArrayList<>(e.getDrops());
        e.getDrops().clear();
        plugin.timeBomb().spawn(victim, loot, head, plugin.getConfig().getBoolean("scenarios.timebomb", false));

        // Rayo solo visual: no hace danio ni prende fuego a los de alrededor.
        if (plugin.getConfig().getBoolean("death-lightning", true) && victim.getLocation().getWorld() != null) {
            victim.getLocation().getWorld().strikeLightningEffect(victim.getLocation());
        }

        plugin.addDeath(victim.getUniqueId());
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

    /** Muestra el nombre del equipo delante del nombre del jugador en el chat. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChatFormat(AsyncPlayerChatEvent e) {
        if (!plugin.getConfig().getBoolean("chat-team-prefix", true)) {
            return;
        }
        TeamManager.UHCTeam team = plugin.teams().getTeam(e.getPlayer().getUniqueId());
        if (team == null) {
            return;
        }
        // En el formato de chat el % es especial, por eso se escapa.
        String prefix = UHCPlugin.color(plugin.tr("chat.team-prefix", "team", team.name(),
                "color", plugin.teams().colorOf(team))).replace("%", "%%");
        e.setFormat(prefix + e.getFormat());
    }

    /**
     * Diagnostico: este plugin no cancela nunca el soltar items. Si el evento llega ya cancelado,
     * otro plugin lo esta bloqueando; se avisa en la consola (maximo una vez cada 10 segundos).
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDropDiagnostic(PlayerDropItemEvent e) {
        if (!e.isCancelled()) {
            return;
        }
        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastDropLog.get(p.getUniqueId());
        if (last != null && now - last < 10_000) {
            return;
        }
        lastDropLog.put(p.getUniqueId(), now);
        plugin.getLogger().warning("Dropping an item was cancelled for " + p.getName()
                + " (gamemode " + p.getGameMode() + ") by ANOTHER plugin or protection, not by UHCCore.");
    }
}
