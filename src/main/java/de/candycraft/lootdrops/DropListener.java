package de.candycraft.lootdrops;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class DropListener implements Listener {

    private final CandyDrops plugin;
    private final Set<UUID> waitingForPack = new HashSet<>();

    DropListener(CandyDrops plugin) {
        this.plugin = plugin;
    }

    private boolean animationDue() {
        return !plugin.data().finished && plugin.inAnimationWindow(plugin.now());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (plugin.packEnabled()) {
            // Erst Resource Pack laden, danach startet die Animation (Weihnachtsmann braucht das Pack).
            waitingForPack.add(p.getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) plugin.sendPack(p);
            }, 10L);
            // Sicherheitsnetz: falls keine Antwort kommt
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && waitingForPack.remove(p.getUniqueId()) && animationDue()) {
                    plugin.animation().play(p, false);
                }
            }, 20L * 40);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && animationDue()) plugin.animation().play(p, false);
            }, 60L);
        }
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent e) {
        if (!plugin.packId().equals(e.getID())) return;
        Player p = e.getPlayer();
        PlayerResourcePackStatusEvent.Status st = e.getStatus();
        if (!waitingForPack.contains(p.getUniqueId())) return;
        switch (st) {
            case SUCCESSFULLY_LOADED -> {
                waitingForPack.remove(p.getUniqueId());
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && animationDue()) plugin.animation().play(p, true);
                }, 20L);
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                waitingForPack.remove(p.getUniqueId());
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && animationDue()) plugin.animation().play(p, false);
                }, 20L);
            }
            default -> { }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        waitingForPack.remove(e.getPlayer().getUniqueId());
        plugin.drops().removeBar(e.getPlayer());
        plugin.countdown().remove(e.getPlayer());
    }

    /** Erstes Oeffnen der Kiste = Drop geclaimt. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        DropManager.Drop d = plugin.drops().active();
        if (d == null || !d.landed || d.opened) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        if (plugin.drops().isDropChest(e.getInventory().getLocation())) {
            plugin.drops().open(d, p);
        }
    }

    /** Leere Kiste wird aufgeraeumt. */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        DropManager.Drop d = plugin.drops().active();
        if (d == null || !d.landed || !d.opened) return;
        Inventory inv = e.getInventory();
        if (!plugin.drops().isDropChest(inv.getLocation())) return;
        for (ItemStack it : inv.getContents()) {
            if (it != null && !it.getType().isAir()) return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> plugin.drops().removeEmptied(d));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.drops().isProtected(e.getBlock())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Component.text("Der LootDrop kann nicht abgebaut werden.", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.drops().isProtected(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.drops().isProtected(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) {
            if (plugin.drops().isProtected(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (plugin.drops().isProtected(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    /** Keine Trichter-Diebstaehle. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent e) {
        if (plugin.drops().isDropChest(e.getSource().getLocation())
                || plugin.drops().isDropChest(e.getDestination().getLocation())) {
            e.setCancelled(true);
        }
    }
}
