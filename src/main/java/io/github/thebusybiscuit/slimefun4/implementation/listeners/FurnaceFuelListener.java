package io.github.thebusybiscuit.slimefun4.implementation.listeners;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.VanillaItem;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * This listener prevents players or hoppers from inserting Slimefun items
 * into furnaces, blast furnaces, or smokers to be used as fuel.
 */
public class FurnaceFuelListener implements Listener {

    public FurnaceFuelListener(@Nonnull Slimefun plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFurnaceBurn(FurnaceBurnEvent e) {
        if (isUnallowedFuel(e.getFuel())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopperInsert(InventoryMoveItemEvent e) {
        Inventory dest = e.getDestination();
        InventoryType type = dest.getType();

        if (type == InventoryType.FURNACE || type == InventoryType.BLAST_FURNACE || type == InventoryType.SMOKER) {
            if (isUnallowedFuel(e.getItem())) {
                Location destLoc = dest.getLocation();
                Location sourceLoc = e.getSource().getLocation();

                if (destLoc != null && sourceLoc != null && sourceLoc.getBlockY() <= destLoc.getBlockY()) {
                    e.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFuelSlotDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryType type = top.getType();

        if (type == InventoryType.FURNACE || type == InventoryType.BLAST_FURNACE || type == InventoryType.SMOKER) {
            if (e.getRawSlots().contains(1)) {
                if (isUnallowedFuel(e.getOldCursor())) {
                    e.setCancelled(true);
                    sendWarning((Player) e.getWhoClicked());
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFuelSlotClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryType type = top.getType();

        if (type == InventoryType.FURNACE || type == InventoryType.BLAST_FURNACE || type == InventoryType.SMOKER) {

            if (e.getRawSlot() == 1) {
                ItemStack itemToCheck = null;

                if (e.getClick() == ClickType.NUMBER_KEY) {
                    itemToCheck = e.getWhoClicked().getInventory().getItem(e.getHotbarButton());
                } else if (e.getClick().name().equals("SWAP_OFFHAND")) {
                    itemToCheck = e.getWhoClicked().getInventory().getItemInOffHand();
                } else {
                    itemToCheck = e.getCursor();
                }

                if (isUnallowedFuel(itemToCheck)) {
                    e.setCancelled(true);
                    sendWarning((Player) e.getWhoClicked());
                    return;
                }
            }

            if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY && e.getRawSlot() >= top.getSize()) {
                if (isUnallowedFuel(e.getCurrentItem())) {

                    Bukkit.getScheduler()
                            .runTaskLater(
                                    Slimefun.instance(),
                                    () -> {
                                        ItemStack fuelSlotItem = top.getItem(1);
                                        if (isUnallowedFuel(fuelSlotItem)) {
                                            top.setItem(1, null);
                                            e.getWhoClicked().getInventory().addItem(fuelSlotItem);
                                            sendWarning((Player) e.getWhoClicked());
                                        }
                                    },
                                    1L);
                }
            }
        }
    }

    /**
     * Checks if the item is a Slimefun item that is not allowed to be used as fuel.
     * Vanilla items wrapped in SlimefunItem (VanillaItem) are excluded.
     */
    private boolean isUnallowedFuel(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        SlimefunItem sfItem = SlimefunItem.getByItem(item);
        return sfItem != null && !(sfItem instanceof VanillaItem);
    }

    private void sendWarning(Player p) {
        Slimefun.getLocalization().sendMessage(p, "furnace.not-working", true);
    }
}
