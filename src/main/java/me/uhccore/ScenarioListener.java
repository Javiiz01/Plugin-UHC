package me.uhccore;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ListIterator;
import java.util.concurrent.ThreadLocalRandom;

/** Reglas del modo UHC: hojas, regeneracion, cabeza dorada y CutClean. */
public final class ScenarioListener implements Listener {

    private final UHCPlugin plugin;

    public ScenarioListener(UHCPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- hojas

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

    // ---------------------------------------------------------------- regeneracion natural

    @EventHandler(ignoreCancelled = true)
    public void onRegen(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player)) {
            return;
        }
        if (!plugin.getConfig().getBoolean("game.disable-natural-regen", true)) {
            return;
        }
        if (!plugin.game().isActive()) {
            return;
        }
        if (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) {
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------- cabeza dorada

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        ItemStack item = e.getItem();
        if (item.getType() != Material.GOLDEN_APPLE || !item.hasItemMeta()) {
            return;
        }
        if (!item.getItemMeta().getPersistentDataContainer()
                .has(plugin.goldenHeadKey(), PersistentDataType.BYTE)) {
            return;
        }
        Player p = e.getPlayer();
        FileConfiguration cfg = plugin.getConfig();
        int ticks = Math.max(1, cfg.getInt("golden-head.regeneration-seconds", 10)) * 20;
        int amplifier = Math.max(0, cfg.getInt("golden-head.regeneration-amplifier", 2));
        // Un tick despues, para que no lo pise el efecto normal de la manzana.
        plugin.getServer().getScheduler().runTask(plugin, () ->
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, amplifier)));
    }

    // ---------------------------------------------------------------- CutClean

    private boolean cutClean(String part) {
        FileConfiguration cfg = plugin.getConfig();
        return cfg.getBoolean("scenarios.cutclean", false) && cfg.getBoolean("cutclean." + part, true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent e) {
        if (!cutClean("ores")) {
            return;
        }
        for (Item item : e.getItems()) {
            ItemStack stack = item.getItemStack();
            Material out = smelt(stack.getType());
            if (out != null) {
                item.setItemStack(new ItemStack(out, stack.getAmount()));
            }
        }
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (e.getEntity() instanceof Player || !cutClean("food")) {
            return;
        }
        ListIterator<ItemStack> it = e.getDrops().listIterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            Material out = cook(stack.getType());
            if (out != null) {
                it.set(new ItemStack(out, stack.getAmount()));
            }
        }
    }

    private static Material smelt(Material m) {
        return switch (m) {
            case RAW_IRON -> Material.IRON_INGOT;
            case RAW_GOLD -> Material.GOLD_INGOT;
            case RAW_COPPER -> Material.COPPER_INGOT;
            case ANCIENT_DEBRIS -> Material.NETHERITE_SCRAP;
            default -> null;
        };
    }

    private static Material cook(Material m) {
        return switch (m) {
            case BEEF -> Material.COOKED_BEEF;
            case PORKCHOP -> Material.COOKED_PORKCHOP;
            case CHICKEN -> Material.COOKED_CHICKEN;
            case MUTTON -> Material.COOKED_MUTTON;
            case RABBIT -> Material.COOKED_RABBIT;
            case COD -> Material.COOKED_COD;
            case SALMON -> Material.COOKED_SALMON;
            default -> null;
        };
    }
}
