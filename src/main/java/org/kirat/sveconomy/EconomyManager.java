package org.kirat.sveconomy;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.ShulkerBox;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class EconomyManager {

    private static final int MAX_CONTAINER_DEPTH = 8;

    private final JavaPlugin plugin;

    private final Map<UUID, BossBar> bossBars = new HashMap<>();
    private final Set<UUID> pendingUpdates = new HashSet<>();

    public EconomyManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public JavaPlugin getPlugin() {
        return plugin;
    }

    public long calculateBalance(Player player) {
        long balance = 0;

        for (ItemStack item : player.getInventory().getContents()) {
            balance += calculateItemBalance(item, 0);
        }

        balance += calculateItemBalance(player.getItemOnCursor(), 0);
        return balance;
    }

    private long calculateItemBalance(ItemStack item, int depth) {
        if (item == null || item.getType() == Material.AIR || depth > MAX_CONTAINER_DEPTH) {
            return 0;
        }

        Material type = item.getType();
        long unitValue = switch (type) {
            case GOLD_NUGGET -> 1;
            case GOLD_INGOT -> 9;
            case GOLD_BLOCK -> 81;
            default -> 0;
        };

        if (unitValue > 0) {
            return item.hasItemMeta() ? 0 : unitValue * item.getAmount();
        }

        if (!item.hasItemMeta()) {
            return 0;
        }

        long nested = 0;
        if (Tag.SHULKER_BOXES.isTagged(type)
                && item.getItemMeta() instanceof BlockStateMeta blockStateMeta
                && blockStateMeta.getBlockState() instanceof ShulkerBox shulkerBox) {
            for (ItemStack inner : shulkerBox.getInventory().getContents()) {
                nested += calculateItemBalance(inner, depth + 1);
            }
        } else if (Tag.ITEMS_BUNDLES.isTagged(type)
                && item.getItemMeta() instanceof BundleMeta bundleMeta
                && bundleMeta.hasItems()) {
            for (ItemStack inner : bundleMeta.getItems()) {
                nested += calculateItemBalance(inner, depth + 1);
            }
        }

        return nested * item.getAmount();
    }

    public void createBossBar(Player player) {

        if (bossBars.containsKey(player.getUniqueId())) {
            return;
        }

        BossBar bossBar = Bukkit.createBossBar(
                "",
                BarColor.YELLOW,
                BarStyle.SOLID
        );

        bossBar.addPlayer(player);

        bossBars.put(player.getUniqueId(), bossBar);

        updateBossBar(player);
    }

    public void updateBossBar(Player player) {
        if (!player.isOnline()) {
            return;
        }

        BossBar bossBar = bossBars.get(player.getUniqueId());

        if (bossBar == null) {
            return;
        }

        long balance = calculateBalance(player);

        bossBar.setTitle(
                "§6🪙 §e" + balance + " монет"
        );

        bossBar.setProgress(1.0);
    }

    public void refresh(Player player) {
        updateBossBar(player);
    }

    public void scheduleRefresh(Player player) {
        UUID uuid = player.getUniqueId();
        if (!pendingUpdates.add(uuid)) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            pendingUpdates.remove(uuid);
            Player online = Bukkit.getPlayer(uuid);
            if (online != null && online.isOnline()) {
                updateBossBar(online);
            }
        });
    }

    public void removeBossBar(Player player) {
        UUID uuid = player.getUniqueId();
        pendingUpdates.remove(uuid);

        BossBar bossBar = bossBars.remove(uuid);

        if (bossBar != null) {
            bossBar.removeAll();
        }
    }

    public void removeAllBossBars() {
        pendingUpdates.clear();

        for (BossBar bossBar : bossBars.values()) {
            bossBar.removeAll();
        }

        bossBars.clear();
    }
}