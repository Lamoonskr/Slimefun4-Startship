package io.github.thebusybiscuit.slimefun4.implementation.listeners;

import city.norain.slimefun4.compatibillty.VersionedEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.VanillaItem;
import io.github.thebusybiscuit.slimefun4.implementation.items.misc.SyntheticEmerald;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * This {@link Listener} prevents any {@link SlimefunItem} from being used to trade with
 * Villagers, with one exception being {@link SyntheticEmerald}.
 *
 * @author TheBusyBiscuit
 *
 */
public class VillagerTradingListener implements Listener {

    public VillagerTradingListener(@Nonnull Slimefun plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPreTradeDrag(InventoryDragEvent e) {
        Inventory topInventory = e.getView().getTopInventory();

        if (topInventory.getType() == InventoryType.MERCHANT) {
            boolean draggedInMerchant = false;
            for (int slot : e.getRawSlots()) {
                if (slot == 0 || slot == 1) {
                    draggedInMerchant = true;
                    break;
                }
            }

            if (draggedInMerchant && isUnallowed(SlimefunItem.getByItem(e.getOldCursor()))) {
                e.setCancelled(true);
                Slimefun.getLocalization().sendMessage((Player) e.getWhoClicked(), "villagers.no-trading", true);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPreTrade(InventoryClickEvent e) {
        Inventory topInventory = e.getView().getTopInventory();

        if (topInventory.getType() == InventoryType.MERCHANT) {

            if (e.getRawSlot() == 2) {
                ItemStack input1 = topInventory.getItem(0);
                ItemStack input2 = topInventory.getItem(1);

                if (isUnallowed(SlimefunItem.getByItem(input1)) || isUnallowed(SlimefunItem.getByItem(input2))) {
                    e.setCancelled(true);
                    e.setResult(Result.DENY);
                    Slimefun.getLocalization().sendMessage((Player) e.getWhoClicked(), "villagers.no-trading", true);
                    return;
                }
            }

            Inventory clickedInventory = VersionedEvent.getClickedInventory(e);
            if (clickedInventory != null) {
                boolean isEnteringMerchant = false;
                ItemStack itemToCheck = null;

                if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                    if (clickedInventory.getType() != InventoryType.MERCHANT) {
                        isEnteringMerchant = true;
                        itemToCheck = e.getCurrentItem();
                    }
                } else if (clickedInventory.getType() == InventoryType.MERCHANT
                    && (e.getSlot() == 0 || e.getSlot() == 1)) {
                    isEnteringMerchant = true;

                    if (e.getClick() == ClickType.NUMBER_KEY) {
                        itemToCheck = e.getWhoClicked().getInventory().getItem(e.getHotbarButton());
                    } else if (e.getClick().name().equals("SWAP_OFFHAND")) {
                        itemToCheck = e.getWhoClicked().getInventory().getItemInOffHand();
                    } else {
                        itemToCheck = e.getCursor();
                    }
                }

                if (isEnteringMerchant && isUnallowed(SlimefunItem.getByItem(itemToCheck))) {
                    e.setCancelled(true);
                    e.setResult(Result.DENY);
                    Slimefun.getLocalization().sendMessage((Player) e.getWhoClicked(), "villagers.no-trading", true);
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTradeSelect(TradeSelectEvent e) {
        Inventory topInventory = e.getView().getTopInventory();
        Player p = (Player) e.getWhoClicked();

        Bukkit.getScheduler()
            .runTaskLater(
                Slimefun.instance(),
                () -> {
                    boolean hasIllegalItem = false;

                    for (int i = 0; i <= 1; i++) {
                        ItemStack inputItem = topInventory.getItem(i);

                        if (isUnallowed(SlimefunItem.getByItem(inputItem))) {
                            p.getInventory().addItem(inputItem);
                            topInventory.setItem(i, null);
                            hasIllegalItem = true;
                        }
                    }

                    if (hasIllegalItem) {
                        Slimefun.getLocalization().sendMessage(p, "villagers.no-trading", true);
                        p.updateInventory();
                    }
                },
                1L);
    }

    private boolean isUnallowed(@Nullable SlimefunItem item) {
        return item != null
            && !(item instanceof VanillaItem)
            && !(item instanceof SyntheticEmerald)
            && !item.isDisabled();
    }
}