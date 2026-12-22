package me.uhccore;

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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Combat log: al pelear con otro jugador quedas "en combate" unos segundos y, si te desconectas,
 * mueres. Opcionalmente (one-vs-one) mientras estas en combate solo puedes pelear con tu rival.
 */
public final class CombatLog implements Listener {

    private final UHCPlugin plugin;
    private final Map<UUID, Long> until = new HashMap<>();
    private final Map<UUID, UUID> opponent = new HashMap<>();
    private final Map<UUID, Long> lastWarning = new HashMap<>();
    private BukkitTask task;

    public CombatLog(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        until.clear();
        opponent.clear();
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("combat-log.enabled", true);
    }

    private boolean oneVsOne() {
        return plugin.getConfig().getBoolean("combat-log.one-vs-one.enabled", false);
    }

    private long seconds() {
        return Math.max(1, plugin.getConfig().getLong("combat-log.seconds", 30));
    }

    public boolean inCombat(UUID id) {
        Long t = until.get(id);
        return t != null && t > System.currentTimeMillis();
    }

    private static Player attackerOf(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player direct) {
            return direct;
        }
        if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    // ---------------------------------------------------------------- 1v1 (sin terceros)

    /** Si p esta en combate con otro, solo puede pelear con ese rival (o con su equipo si se permite). */
    private boolean partnerOk(Player p, Player other) {
        if (!inCombat(p.getUniqueId())) {
            return true;
        }
        UUID opp = opponent.get(p.getUniqueId());
        if (opp == null || opp.equals(other.getUniqueId())) {
            return true;
        }
        return plugin.getConfig().getBoolean("combat-log.one-vs-one.allow-opponent-team", true)
                && plugin.teams().sameTeam(opp, other.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onThirdParty(EntityDamageByEntityEvent e) {
        if (!enabled() || !oneVsOne() || !(e.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(e);
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (!partnerOk(attacker, victim) || !partnerOk(victim, attacker)) {
            e.setCancelled(true);
            long now = System.currentTimeMillis();
            Long last = lastWarning.get(attacker.getUniqueId());
            if (last == null || now - last >= 1000) {
                lastWarning.put(attacker.getUniqueId(), now);
                plugin.msg(attacker, "combat.third-party");
            }
        }
    }

    // ---------------------------------------------------------------- marcar combate

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(e);
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        if (plugin.teams().sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
            return;
        }
        tag(attacker, victim);
    }

    private void tag(Player a, Player b) {
        long expire = System.currentTimeMillis() + seconds() * 1000L;
        boolean aNew = !inCombat(a.getUniqueId());
        boolean bNew = !inCombat(b.getUniqueId());
        until.put(a.getUniqueId(), expire);
        until.put(b.getUniqueId(), expire);
        opponent.put(a.getUniqueId(), b.getUniqueId());
        opponent.put(b.getUniqueId(), a.getUniqueId());
        if (aNew) {
            plugin.msg(a, "combat.enter", "seconds", String.valueOf(seconds()));
        }
        if (bNew) {
            plugin.msg(b, "combat.enter", "seconds", String.valueOf(seconds()));
        }
    }

    private void tick() {
        if (!enabled()) {
            until.clear();
            opponent.clear();
            return;
        }
        long now = System.currentTimeMillis();
        boolean actionbar = plugin.getConfig().getBoolean("combat-log.actionbar", true);
        for (Map.Entry<UUID, Long> en : new ArrayList<>(until.entrySet())) {
            UUID id = en.getKey();
            Player p = Bukkit.getPlayer(id);
            if (en.getValue() <= now) {
                until.remove(id);
                opponent.remove(id);
                if (p != null) {
                    plugin.msg(p, "combat.leave");
                }
            } else if (p != null && actionbar) {
                int left = (int) Math.ceil((en.getValue() - now) / 1000.0);
                String text = UHCPlugin.color(plugin.tr("combat.actionbar", "seconds", String.valueOf(left)));
                p.spigot().sendMessage(ChatMessageType.ACTION_BAR,
                        new TextComponent(TextComponent.fromLegacyText(text)));
            }
        }
    }

    // ---------------------------------------------------------------- desconexion y muerte

    /** Resultado de desconectarse: si estaba en combate, contra quien y si murio al instante. */
    public record QuitResult(boolean tagged, String opponent, boolean killed) {
    }

    /** Lo llama GameListener cuando un jugador se desconecta. */
    public QuitResult onQuit(Player p) {
        UUID id = p.getUniqueId();
        boolean tagged = enabled() && inCombat(id);
        UUID oppId = opponent.get(id);
        until.remove(id);
        opponent.remove(id);
        if (!tagged) {
            return new QuitResult(false, null, false);
        }
        String oppName = oppId != null ? Bukkit.getOfflinePlayer(oppId).getName() : null;
        if (oppName == null) {
            oppName = "?";
        }
        // kill-on-quit: true = muere al instante; false = tiene un tiempo para volver (durante la partida).
        if (plugin.getConfig().getBoolean("combat-log.kill-on-quit", false) && !p.isDead()) {
            plugin.broadcast(plugin.tr("combat.logout", "player", p.getName()));
            p.setHealth(0.0);
            return new QuitResult(true, oppName, true);
        }
        return new QuitResult(true, oppName, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        UUID dead = e.getEntity().getUniqueId();
        until.remove(dead);
        opponent.remove(dead);
        // Quien peleaba contra el muerto deja de estar en combate con el.
        for (Map.Entry<UUID, UUID> en : new ArrayList<>(opponent.entrySet())) {
            if (en.getValue().equals(dead)) {
                until.remove(en.getKey());
                opponent.remove(en.getKey());
            }
        }
    }
}
