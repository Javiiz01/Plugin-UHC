package me.uhccore;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Escenario TimeBomb: el muerto deja cofres con su botin que explotan pasado un tiempo. */
public final class TimeBomb {

    private static final Set<Material> REPLACEABLE = Set.of(
            Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
            Material.DEAD_BUSH, Material.VINE, Material.SNOW);

    private final UHCPlugin plugin;

    public TimeBomb(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean canPlace(Block b) {
        World w = b.getWorld();
        if (b.getY() < w.getMinHeight() || b.getY() >= w.getMaxHeight()) {
            return false;
        }
        return b.getType().isAir() || b.isLiquid() || REPLACEABLE.contains(b.getType());
    }

    public void spawn(Player victim, List<ItemStack> loot) {
        Location loc = victim.getLocation();
        World w = loc.getWorld();
        if (w == null) {
            return;
        }
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack it : loot) {
            if (it != null && !it.getType().isAir()) {
                remaining.add(it);
            }
        }

        Block first = loc.getBlock();
        if (!canPlace(first)) {
            first = first.getRelative(BlockFace.UP);
        }
        if (!canPlace(first)) {
            for (ItemStack it : remaining) {
                w.dropItemNaturally(loc, it);
            }
            return;
        }

        final List<Block> chests = new ArrayList<>();
        first.setType(Material.CHEST, false);
        chests.add(first);
        BlockFace[] sides = {BlockFace.EAST, BlockFace.WEST, BlockFace.NORTH, BlockFace.SOUTH};
        for (BlockFace face : sides) {
            Block candidate = first.getRelative(face);
            if (canPlace(candidate)) {
                candidate.setType(Material.CHEST, false);
                chests.add(candidate);
                break;
            }
        }

        for (Block c : chests) {
            if (remaining.isEmpty()) {
                break;
            }
            Chest state = (Chest) c.getState();
            Map<Integer, ItemStack> left = state.getBlockInventory().addItem(remaining.toArray(new ItemStack[0]));
            remaining = new ArrayList<>(left.values());
        }
        for (ItemStack it : remaining) {
            w.dropItemNaturally(loc, it);
        }

        int seconds = Math.max(1, plugin.getConfig().getInt("timebomb.seconds", 30));
        float power = (float) plugin.getConfig().getDouble("timebomb.explosion-power", 4.0);
        boolean breakBlocks = plugin.getConfig().getBoolean("timebomb.break-blocks", true);
        final Location center = first.getLocation().add(0.5, 0.5, 0.5);

        plugin.broadcast("&cTimeBomb: el cofre de &f" + victim.getName() + " &cexplota en &f" + seconds
                + "s &7(" + center.getBlockX() + ", " + center.getBlockY() + ", " + center.getBlockZ() + ")");

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Block c : chests) {
                if (c.getType() == Material.CHEST) {
                    Chest st = (Chest) c.getState();
                    st.getBlockInventory().clear();
                    c.setType(Material.AIR, false);
                }
            }
            w.createExplosion(center, power, false, breakBlocks);
        }, seconds * 20L);
    }
}
