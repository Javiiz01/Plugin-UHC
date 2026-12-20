package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class UHCCommand implements TabExecutor {

    private static final Set<Material> UNSAFE = Set.of(
            Material.MAGMA_BLOCK, Material.CACTUS, Material.FIRE, Material.SOUL_FIRE,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.POWDER_SNOW,
            Material.SWEET_BERRY_BUSH, Material.POINTED_DRIPSTONE);

    private final UHCPlugin plugin;

    public UHCCommand(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            plugin.send(sender, "&eUso: /uhc pvp <on|off> | /uhc tprandom | /uhc reset | /uhc reload");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "pvp" -> {
                if (args.length < 2) {
                    plugin.send(sender, "&eEl PvP esta " + (plugin.isPvp() ? "&aACTIVO" : "&cINACTIVO")
                            + "&e. Uso: /uhc pvp <on|off>");
                    return true;
                }
                String v = args[1].toLowerCase(Locale.ROOT);
                if (v.equals("on")) {
                    plugin.setPvp(true);
                    Bukkit.broadcastMessage(UHCPlugin.color("&6[UHC] &cEl PvP ha sido ACTIVADO."));
                } else if (v.equals("off")) {
                    plugin.setPvp(false);
                    Bukkit.broadcastMessage(UHCPlugin.color("&6[UHC] &aEl PvP ha sido DESACTIVADO."));
                } else {
                    plugin.send(sender, "&cUso: /uhc pvp <on|off>");
                    return true;
                }
                plugin.scoreboard().updateAll();
            }
            case "tprandom" -> randomTeleport(sender);
            case "reload" -> {
                plugin.reloadConfig();
                plugin.scoreboard().updateAll();
                plugin.send(sender, "&aConfiguracion recargada.");
            }
            case "reset" -> {
                plugin.resetAll();
                plugin.scoreboard().updateAll();
                plugin.send(sender, "&aKills y equipos reiniciados.");
            }
            default -> plugin.send(sender, "&eUso: /uhc pvp <on|off> | /uhc tprandom | /uhc reset | /uhc reload");
        }
        return true;
    }

    private void randomTeleport(CommandSender sender) {
        World world = sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().get(0);
        if (world.getEnvironment() != World.Environment.NORMAL) {
            plugin.send(sender, "&cEl tp random solo funciona en el overworld.");
            return;
        }
        // Los companeros de equipo caen juntos en el mismo punto.
        Map<String, Location> spots = new HashMap<>();
        int count = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            TeamManager.UHCTeam team = plugin.teams().getTeam(target.getUniqueId());
            String key = team != null ? "t:" + team.name().toLowerCase() : "p:" + target.getUniqueId();
            Location spot = spots.computeIfAbsent(key, k -> randomLocation(world));
            Location dest = spot.clone();
            dest.setYaw(target.getLocation().getYaw());
            dest.setPitch(target.getLocation().getPitch());
            target.teleport(dest);
            count++;
        }
        plugin.send(sender, "&aSe teletransportaron " + count + " jugadores a posiciones aleatorias.");
    }

    private Location randomLocation(World w) {
        WorldBorder border = w.getWorldBorder();
        Location c = border.getCenter();
        double margin = plugin.getConfig().getDouble("tp-border-margin", 10);
        double half = Math.max(1, border.getSize() / 2.0 - margin);
        ThreadLocalRandom r = ThreadLocalRandom.current();

        for (int i = 0; i < 50; i++) {
            int x = (int) Math.floor(c.getX() + r.nextDouble(-half, half));
            int z = (int) Math.floor(c.getZ() + r.nextDouble(-half, half));
            int y = w.getHighestBlockYAt(x, z);
            Block ground = w.getBlockAt(x, y, z);
            if (ground.isLiquid() || Tag.LEAVES.isTagged(ground.getType())
                    || UNSAFE.contains(ground.getType())) {
                continue;
            }
            Location dest = new Location(w, x + 0.5, y + 1, z + 0.5);
            if (!border.isInside(dest)) {
                continue;
            }
            return dest;
        }
        int y = w.getHighestBlockYAt(c.getBlockX(), c.getBlockZ());
        return new Location(w, c.getX(), y + 1, c.getZ());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("pvp", "tprandom", "reset", "reload");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("pvp")) {
            return List.of("on", "off");
        }
        return List.of();
    }
}
