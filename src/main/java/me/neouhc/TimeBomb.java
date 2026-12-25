package me.neouhc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Skull;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.scheduler.BukkitRunnable;

public final class TimeBomb {
   private static final Set<Material> REPLACEABLE = Set.of(
      Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN, Material.DEAD_BUSH, Material.VINE, Material.SNOW
   );
   private final NeoUHC plugin;
   private final Set<ArmorStand> holograms = new HashSet();
   private final Set<BukkitRunnable> running = new HashSet();

   public TimeBomb(NeoUHC plugin) {
      this.plugin = plugin;
   }

   private static boolean canPlace(Block b) {
      World w = b.getWorld();
      return b.getY() >= w.getMinHeight() && b.getY() < w.getMaxHeight() ? b.getType().isAir() || b.isLiquid() || REPLACEABLE.contains(b.getType()) : false;
   }

   private static void place(Block b, Type type, boolean physics) {
      b.setType(Material.CHEST, false);
      Chest data = (Chest)b.getBlockData();
      data.setFacing(BlockFace.NORTH);
      data.setType(type);
      b.setBlockData(data, physics);
   }

   private static boolean placeDouble(Block west, Block east) {
      Type single = Type.SINGLE;
      place(west, single, false);
      Type[] attempts = new Type[]{Type.LEFT, Type.RIGHT};

      for (Type t : attempts) {
         place(east, t, true);
         Chest data = (Chest)west.getBlockData();
         if (data.getType() != single) {
            return true;
         }
      }

      place(east, single, false);
      return false;
   }

   private boolean placePike(Block origin, List<Block> chests, PlayerProfile profile) {
      int[][] offsets = new int[][]{{0, 2}, {0, -2}, {3, 0}, {-3, 0}, {2, 2}, {-2, -2}, {2, -2}, {-2, 2}};
      int[] levels = new int[]{0, 1, -1, 2};

      for (int[] o : offsets) {
         for (int dy : levels) {
            Block bedrock = origin.getRelative(o[0], dy, o[1]);
            Block fence = bedrock.getRelative(BlockFace.UP);
            Block top = fence.getRelative(BlockFace.UP);
            if (!chests.contains(bedrock) && !chests.contains(fence) && !chests.contains(top) && canPlace(bedrock) && canPlace(fence) && canPlace(top)) {
               bedrock.setType(Material.BEDROCK, false);
               fence.setType(Material.NETHER_BRICK_FENCE, false);
               top.setType(Material.PLAYER_HEAD, false);
               if (top.getState() instanceof Skull skull) {
                  skull.setOwnerProfile(profile);
                  skull.update(true, false);
               }

               return true;
            }
         }
      }

      return false;
   }

   public void shutdown() {
      for (BukkitRunnable r : new ArrayList<BukkitRunnable>(this.running)) {
         r.cancel();
      }

      this.running.clear();

      for (ArmorStand stand : this.holograms) {
         stand.remove();
      }

      this.holograms.clear();
   }

   public void spawn(Player victim, List<ItemStack> loot, ItemStack head, boolean explode) {
      this.spawn(victim.getName(), victim.getLocation(), loot, head, victim.getPlayerProfile(), explode);
   }

   public void spawn(String victimName, Location loc, List<ItemStack> loot, ItemStack head, PlayerProfile profile, boolean explode) {
      final World w = loc.getWorld();
      if (w != null) {
         List<ItemStack> remaining = new ArrayList<>();

         for (ItemStack it : loot) {
            if (it != null && !it.getType().isAir()) {
               remaining.add(it);
            }
         }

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

            place(single, Type.SINGLE, false);
            chests.add(single);
         }

         boolean pike = this.plugin.getConfig().getBoolean("death-pike", true) && profile != null && this.placePike((Block)chests.get(0), chests, profile);
         if (!pike && head != null) {
            remaining.add(head);
         }

         for (Block c : chests) {
            if (remaining.isEmpty()) {
               break;
            }

            org.bukkit.block.Chest half = (org.bukkit.block.Chest)c.getState();
            Map<Integer, ItemStack> left = half.getBlockInventory().addItem((ItemStack[])remaining.toArray(new ItemStack[0]));
            remaining = new ArrayList<>(left.values());
         }

         for (ItemStack it : remaining) {
            w.dropItemNaturally(loc, it);
         }

         if (explode) {
            double cx = 0.0;
            double cz = 0.0;

            for (Block c : chests) {
               cx += c.getX() + 0.5;
               cz += c.getZ() + 0.5;
            }

            cx /= chests.size();
            cz /= chests.size();
            double by = ((Block)chests.get(0)).getY();
            final Location center = new Location(w, cx, by + 0.5, cz);
            int seconds = Math.max(1, this.plugin.getConfig().getInt("timebomb.seconds", 30));
            final float power = (float)this.plugin.getConfig().getDouble("timebomb.explosion-power", 4.0);
            final boolean breakBlocks = this.plugin.getConfig().getBoolean("timebomb.break-blocks", true);
            this.plugin
               .broadcast(
                  this.plugin
                     .tr(
                        "timebomb.warning",
                        "player",
                        victimName,
                        "seconds",
                        String.valueOf(seconds),
                        "x",
                        String.valueOf(((Block)chests.get(0)).getX()),
                        "y",
                        String.valueOf(((Block)chests.get(0)).getY()),
                        "z",
                        String.valueOf(((Block)chests.get(0)).getZ())
                     )
               );
            final ArmorStand stand = (ArmorStand)w.spawn(new Location(w, cx, by + 1.0, cz), ArmorStand.class);
            stand.setVisible(false);
            stand.setGravity(false);
            stand.setMarker(true);
            stand.setSmall(true);
            stand.setInvulnerable(true);
            stand.setPersistent(false);
            stand.setCustomNameVisible(true);
            this.holograms.add(stand);
            final int total = seconds;
            BukkitRunnable runnable = new BukkitRunnable() {
               int secondsLeft = total;

               public void run() {
                  if (this.secondsLeft > 0) {
                     stand.setCustomName(NeoUHC.color(TimeBomb.this.plugin.tr("timebomb.hologram", "seconds", String.valueOf(this.secondsLeft))));
                     this.secondsLeft--;
                  } else {
                     for (Block c : chests) {
                        if (c.getType() == Material.CHEST) {
                           org.bukkit.block.Chest st = (org.bukkit.block.Chest)c.getState();
                           st.getBlockInventory().clear();
                           c.setType(Material.AIR, false);
                        }
                     }

                     stand.remove();
                     TimeBomb.this.holograms.remove(stand);
                     TimeBomb.this.running.remove(this);
                     this.cancel();
                     w.createExplosion(center, power, false, breakBlocks);
                  }
               }
            };
            this.running.add(runnable);
            runnable.runTaskTimer(this.plugin, 0L, 20L);
         }
      }
   }
}
