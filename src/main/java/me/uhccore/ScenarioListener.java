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
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.ListIterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Reglas del modo UHC: hojas, regeneracion, cabeza dorada y CutClean. */
public final class ScenarioListener implements Listener {

    private final UHCPlugin plugin;
    /** Momento (ms) a partir del cual cada jugador puede volver a comer una cabeza dorada. */
    private final Map<UUID, Long> goldenHeadReady = new HashMap<>();
    private final Map<UUID, Long> lastCooldownMessage = new HashMap<>();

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
        if (plugin.naturalRegenAllowed()) {
            return;
        }
        if (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) {
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------- cabeza dorada

    private boolean isGoldenHead(ItemStack item) {
        return item != null && item.getType() == Material.GOLDEN_APPLE && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer()
                .has(plugin.goldenHeadKey(), PersistentDataType.BYTE);
    }

    /** Segundos que le faltan al jugador para poder comer otra cabeza dorada (0 = ya puede). */
    private int cooldownLeft(Player p) {
        Long ready = goldenHeadReady.get(p.getUniqueId());
        if (ready == null) {
            return 0;
        }
        long ms = ready - System.currentTimeMillis();
        return ms <= 0 ? 0 : (int) Math.ceil(ms / 1000.0);
    }

    /** Avisa en el chat cuanto falta (como maximo una vez por segundo para no llenar el chat). */
    private void showCooldown(Player p, int seconds) {
        long now = System.currentTimeMillis();
        Long last = lastCooldownMessage.get(p.getUniqueId());
        if (last != null && now - last < 1000) {
            return;
        }
        lastCooldownMessage.put(p.getUniqueId(), now);
        p.sendMessage(UHCPlugin.color(plugin.tr("prefix")
                + plugin.tr("golden-head.cooldown", "seconds", String.valueOf(seconds))));
    }

    /** Durante el cooldown ni siquiera empieza la animacion de comer (sin bloquear otras interacciones). */
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!isGoldenHead(e.getItem())) {
            return;
        }
        int left = cooldownLeft(e.getPlayer());
        if (left > 0) {
            e.setUseItemInHand(Event.Result.DENY);
            showCooldown(e.getPlayer(), left);
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        if (!isGoldenHead(e.getItem())) {
            return;
        }
        Player p = e.getPlayer();
        int left = cooldownLeft(p);
        if (left > 0) {
            e.setCancelled(true);
            showCooldown(p, left);
            return;
        }
        FileConfiguration cfg = plugin.getConfig();
        long cooldownMs = Math.max(0, cfg.getInt("golden-head.cooldown-seconds", 10)) * 1000L;
        goldenHeadReady.put(p.getUniqueId(), System.currentTimeMillis() + cooldownMs);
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
