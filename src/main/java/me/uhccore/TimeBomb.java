package me.uhccore;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Skull;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lo que queda al morir un jugador: un cofre doble con su botin y su cabeza sobre una valla del
 * Nether con un bloque de bedrock debajo. Con el escenario TimeBomb el cofre ademas explota.
 */
public final class TimeBomb {

    private static final Set<Material> REPLACEABLE = Set.of(
            Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
            Material.DEAD_BUSH, Material.VINE, Material.SNOW);

    private final UHCPlugin plugin;
    private final Set<ArmorStand> holograms = new HashSet<>();
    private final Set<BukkitRunnable> running = new HashSet<>();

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

    private static void place(Block b, org.bukkit.block.data.type.Chest.Type type, boolean physics) {
        b.setType(Material.CHEST, false);
        org.bukkit.block.data.type.Chest data = (org.bukkit.block.data.type.Chest) b.getBlockData();
        data.setFacing(BlockFace.NORTH);
        data.setType(type);
        b.setBlockData(data, physics);
    }

    /**
     * Coloca dos cofres juntos y comprueba que el juego los haya unido en uno doble.
     * Se prueba LEFT y RIGHT en el segundo cofre: con las fisicas activadas, el primero
     * se une solo cuando el segundo apunta hacia el (asi no dependemos de la orientacion).
     */
    private static boolean placeDouble(Block west, Block east) {
        org.bukkit.block.data.type.Chest.Type single = org.bukkit.block.data.type.Chest.Type.SINGLE;
        place(west, single, false);
        org.bukkit.block.data.type.Chest.Type[] attempts = {
                org.bukkit.block.data.type.Chest.Type.LEFT, org.bukkit.block.data.type.Chest.Type.RIGHT};
        for (org.bukkit.block.data.type.Chest.Type t : attempts) {
            place(east, t, true);
            org.bukkit.block.data.type.Chest data = (org.bukkit.block.data.type.Chest) west.getBlockData();
            if (data.getType() != single) {
                return true;
            }
        }
        place(east, single, false);
        return false;
    }

    /** Bedrock abajo, valla del Nether encima y la cabeza del jugador arriba del todo. */
    private boolean placePike(Block origin, List<Block> chests, PlayerProfile profile) {
        int[][] offsets = {{0, 2}, {0, -2}, {3, 0}, {-3, 0}, {2, 2}, {-2, -2}, {2, -2}, {-2, 2}};
        int[] levels = {0, 1, -1, 2};
        for (int[] o : offsets) {
            for (int dy : levels) {
                Block bedrock = origin.getRelative(o[0], dy, o[1]);
                Block fence = bedrock.getRelative(BlockFace.UP);
                Block top = fence.getRelative(BlockFace.UP);
                if (chests.contains(bedrock) || chests.contains(fence) || chests.contains(top)) {
                    continue;
                }
                if (!canPlace(bedrock) || !canPlace(fence) || !canPlace(top)) {
                    continue;
                }
                bedrock.setType(Material.BEDROCK, false);
                fence.setType(Material.NETHER_BRICK_FENCE, false);
                top.setType(Material.PLAYER_HEAD, false);
                BlockState state = top.getState();
                if (state instanceof Skull skull) {
                    skull.setOwnerProfile(profile);
                    skull.update(true, false);
                }
                return true;
            }
        }
        return false;
    }

    /** Cancela las cuentas atras y borra los hologramas (al apagar el plugin). */
    public void shutdown() {
        for (BukkitRunnable r : new ArrayList<>(running)) {
            r.cancel();
        }
        running.clear();
        for (ArmorStand stand : holograms) {
            stand.remove();
        }
        holograms.clear();
    }

    public void spawn(Player victim, List<ItemStack> loot, ItemStack head, boolean explode) {
        spawn(victim.getName(), victim.getLocation(), loot, head, victim.getPlayerProfile(), explode);
    }

    /**
     * @param head item de la cabeza: solo va al cofre si no se pudo poner la cabeza sobre la valla
     * @param profile perfil (skin) del jugador para la cabeza de la valla
     */
    public void spawn(String victimName, Location loc, List<ItemStack> loot, ItemStack head,
                      PlayerProfile profile, boolean explode) {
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

        // Busca sitio para un cofre DOBLE: dos bloques libres uno junto al otro (oeste/este).
        Block base = loc.getBlock();
        Block west = null;
        Block east = null;
        for (int dy = 0; dy <= 1 && west == null; dy++) {
            Block b = base.getRelative(0, dy, 0);
            if (canPlace(b) && canPlace(b.getRelative(BlockFace.EAST))) {
                west = b;
                east = b.getRelative(BlockFace.EAST);
            } else if (canPlace(b) && canPlace(b.getRelative(BlockFace.WEST))) {
                east = b;
                west = b.getRelative(BlockFace.WEST);
            }
        }

        final List<Block> chests = new ArrayList<>();
        if (west != null) {
            placeDouble(west, east);
            chests.add(west);
            chests.add(east);
        } else {
            // Sin sitio para uno doble: cofre simple.
            Block single = null;
            for (int dy = 0; dy <= 1 && single == null; dy++) {
                Block b = base.getRelative(0, dy, 0);
                if (canPlace(b)) {
                    single = b;
                }
            }
            if (single == null) {
                if (head != null) {
                    remaining.add(head);
                }
                for (ItemStack it : remaining) {
                    w.dropItemNaturally(loc, it);
                }
                return;
            }
            place(single, org.bukkit.block.data.type.Chest.Type.SINGLE, false);
            chests.add(single);
        }

        // Cabeza sobre una valla con bedrock debajo; si no hay sitio, la cabeza va al cofre.
        boolean pike = plugin.getConfig().getBoolean("death-pike", true) && profile != null
                && placePike(chests.get(0), chests, profile);
        if (!pike && head != null) {
            remaining.add(head);
        }

        // Se llena cada mitad (27 + 27 huecos); lo que sobre cae al suelo.
        for (Block c : chests) {
            if (remaining.isEmpty()) {
                break;
            }
            Chest half = (Chest) c.getState();
            Map<Integer, ItemStack> left = half.getBlockInventory().addItem(remaining.toArray(new ItemStack[0]));
            remaining = new ArrayList<>(left.values());
        }
        for (ItemStack it : remaining) {
            w.dropItemNaturally(loc, it);
        }

        if (!explode) {
            return;
        }

        // Centro del cofre (o de los dos) para el holograma y la explosion.
        double cx = 0;
        double cz = 0;
        for (Block c : chests) {
            cx += c.getX() + 0.5;
            cz += c.getZ() + 0.5;
        }
        cx /= chests.size();
        cz /= chests.size();
        double by = chests.get(0).getY();
        final Location center = new Location(w, cx, by + 0.5, cz);

        int seconds = Math.max(1, plugin.getConfig().getInt("timebomb.seconds", 30));
        float power = (float) plugin.getConfig().getDouble("timebomb.explosion-power", 4.0);
        boolean breakBlocks = plugin.getConfig().getBoolean("timebomb.break-blocks", true);

        plugin.broadcast(plugin.tr("timebomb.warning", "player", victimName,
                "seconds", String.valueOf(seconds),
                "x", String.valueOf(chests.get(0).getX()),
                "y", String.valueOf(chests.get(0).getY()),
                "z", String.valueOf(chests.get(0).getZ())));

        // Holograma con los segundos encima del cofre.
        final ArmorStand stand = w.spawn(new Location(w, cx, by + 1.0, cz), ArmorStand.class);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setMarker(true);
        stand.setSmall(true);
        stand.setInvulnerable(true);
        stand.setPersistent(false);
        stand.setCustomNameVisible(true);
        holograms.add(stand);

        final int total = seconds;
        BukkitRunnable runnable = new BukkitRunnable() {
            int secondsLeft = total;

            @Override
            public void run() {
                if (secondsLeft > 0) {
                    stand.setCustomName(UHCPlugin.color(
                            plugin.tr("timebomb.hologram", "seconds", String.valueOf(secondsLeft))));
                    secondsLeft--;
                    return;
                }
                for (Block c : chests) {
                    if (c.getType() == Material.CHEST) {
                        Chest st = (Chest) c.getState();
                        st.getBlockInventory().clear();
                        c.setType(Material.AIR, false);
                    }
                }
                stand.remove();
                holograms.remove(stand);
                running.remove(this);
                cancel();
                w.createExplosion(center, power, false, breakBlocks);
            }
        };
        running.add(runnable);
        runnable.runTaskTimer(plugin, 0L, 20L);
    }
}
