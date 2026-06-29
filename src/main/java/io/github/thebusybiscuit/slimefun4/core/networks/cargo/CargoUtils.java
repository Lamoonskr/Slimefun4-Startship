package io.github.thebusybiscuit.slimefun4.core.networks.cargo;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoInsertEvent;
import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoWithdrawEvent;
import io.github.bakedlibs.dough.inventory.InvUtils;
import io.github.thebusybiscuit.slimefun4.core.debug.Debug;
import io.github.thebusybiscuit.slimefun4.core.debug.TestCase;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.utils.SlimefunUtils;
import io.github.thebusybiscuit.slimefun4.utils.itemstack.ItemStackWrapper;
import io.github.thebusybiscuit.slimefun4.utils.tags.SlimefunTag;
import io.papermc.lib.PaperLib;
import java.util.Map;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.DirtyChestMenu;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;


final class CargoUtils {

    private static final int[] FILTER_SLOTS = {19, 20, 21, 28, 29, 30, 37, 38, 39};

    private CargoUtils() {}

    static boolean hasInventory(@Nullable Block block) {
        if (block == null) return false;
        return SlimefunTag.CARGO_SUPPORTED_STORAGE_BLOCKS.isTagged(block.getType());
    }

    @Nonnull
    static int[] getInputSlotRange(@Nonnull Inventory inv, @Nullable ItemStack item) {
        if (inv instanceof FurnaceInventory) {
            if (item != null && item.getType().isFuel()) {
                return isSmeltable(item, true) ? new int[] {0, 2} : new int[] {1, 2};
            }
            return new int[] {0, 1};
        } else if (inv instanceof BrewerInventory) {
            if (isPotion(item)) return new int[] {0, 3};
            if (item != null && item.getType() == Material.BLAZE_POWDER) return new int[] {4, 5};
            return new int[] {3, 4};
        }
        return new int[] {0, inv.getSize()};
    }

    @Nonnull
    static int[] getOutputSlotRange(@Nonnull Inventory inv) {
        if (inv instanceof FurnaceInventory) return new int[] {2, 3};
        if (inv instanceof BrewerInventory) return new int[] {0, 3};
        return new int[] {0, inv.getSize()};
    }


    @Nullable static ItemStack withdraw(
        AbstractItemNetwork network,
        Map<Location, Inventory> inventories,
        Block node,
        Block target,
        ItemStack template) {

        DirtyChestMenu menu = getChestMenu(target);

        if (menu == null) {
            if (hasInventory(target)) {
                Inventory inventory = inventories.get(target.getLocation());
                if (inventory == null) {
                    BlockState state = PaperLib.getBlockState(target, false).getState();
                    if (state instanceof InventoryHolder holder) {
                        inventory = holder.getInventory();
                        inventories.put(target.getLocation(), inventory);
                    }
                }
                if (inventory != null) {
                    return withdrawFromVanillaInventory(network, node, template, inventory);
                }
            }
            return null;
        }


        for (int slot : menu.getPreset().getSlotsAccessedByItemTransport(menu, ItemTransportFlow.WITHDRAW, null)) {
            ItemStack is = menu.getItemInSlot(slot);
            if (is != null && is.getType() != Material.AIR && matchesFilter(network, node, is)) {
                int amountToTake = Math.min(is.getAmount(), template.getAmount());
                ItemStack result = is.clone();
                result.setAmount(amountToTake);

                if (is.getAmount() > amountToTake) {
                    is.setAmount(is.getAmount() - amountToTake);
                    menu.replaceExistingItem(slot, is);
                } else {
                    menu.replaceExistingItem(slot, null);
                }
                return result;
            }
        }
        return null;
    }

    @Nullable static ItemStack withdrawFromVanillaInventory(
        AbstractItemNetwork network, Block node, ItemStack template, Inventory inv) {

        ItemStack[] contents = inv.getContents();
        int[] range = getOutputSlotRange(inv);

        for (int slot = range[0]; slot < range[1]; slot++) {
            ItemStack itemInSlot = contents[slot];
            if (itemInSlot != null && itemInSlot.getType() != Material.AIR && matchesFilter(network, node, itemInSlot)) {
                int amountToTake = Math.min(itemInSlot.getAmount(), template.getAmount());
                ItemStack result = itemInSlot.clone();
                result.setAmount(amountToTake);

                if (itemInSlot.getAmount() > amountToTake) {
                    itemInSlot.setAmount(itemInSlot.getAmount() - amountToTake);
                } else {
                    inv.setItem(slot, null);
                }
                return result;
            }
        }
        return null;
    }


    @Nullable static ItemStackAndInteger withdraw(
        AbstractItemNetwork network, Map<Location, Inventory> inventories, Block node, Block target) {
        DirtyChestMenu menu = getChestMenu(target);

        if (menu != null) {
            var event = new CargoWithdrawEvent(node, target, menu.toInventory());
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) return null;

            for (int slot : menu.getPreset().getSlotsAccessedByItemTransport(menu, ItemTransportFlow.WITHDRAW, null)) {
                ItemStack is = menu.getItemInSlot(slot);
                if (is != null && matchesFilter(network, node, is)) {
                    menu.replaceExistingItem(slot, null);
                    return new ItemStackAndInteger(is, slot);
                }
            }
        } else if (hasInventory(target)) {
            Inventory inventory = inventories.get(target.getLocation());
            if (inventory == null) {
                BlockState state = PaperLib.getBlockState(target, false).getState();
                if (state instanceof InventoryHolder holder) {
                    inventory = holder.getInventory();
                    inventories.put(target.getLocation(), inventory);
                }
            }
            if (inventory != null) {
                var event = new CargoWithdrawEvent(node, target, inventory);
                Bukkit.getPluginManager().callEvent(event);
                if (!event.isCancelled()) return withdrawFromVanillaInventory(network, node, inventory);
            }
        }
        return null;
    }

    @Nullable private static ItemStackAndInteger withdrawFromVanillaInventory(
        AbstractItemNetwork network, Block node, Inventory inv) {
        ItemStack[] contents = inv.getContents();
        int[] range = getOutputSlotRange(inv);

        for (int slot = range[0]; slot < range[1]; slot++) {
            ItemStack item = contents[slot];
            if (item != null && matchesFilter(network, node, item)) {
                inv.setItem(slot, null);
                return new ItemStackAndInteger(item, slot);
            }
        }
        return null;
    }
    

    @Nullable static ItemStack insert(AbstractItemNetwork network, Map<Location, Inventory> inventories, Block node, Block target, boolean smartFill, ItemStack stack, ItemStackWrapper wrapper) {
        if (!matchesFilter(network, node, stack)) return stack;

        DirtyChestMenu menu = getChestMenu(target);
        if (menu == null) {
            if (hasInventory(target)) {
                Inventory inventory = inventories.get(target.getLocation());
                if (inventory == null) {
                    BlockState state = PaperLib.getBlockState(target, false).getState();
                    if (state instanceof InventoryHolder holder) {
                        inventory = holder.getInventory();
                        inventories.put(target.getLocation(), inventory);
                    }
                }
                if (inventory != null) {
                    var event = new CargoInsertEvent(node, target, inventory);
                    Bukkit.getPluginManager().callEvent(event);
                    if (!event.isCancelled()) return insertIntoVanillaInventory(stack, wrapper, smartFill, inventory);
                }
            }
            return stack;
        }

        var event = new CargoInsertEvent(node, target, menu.toInventory());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return stack;

        for (int slot : menu.getPreset().getSlotsAccessedByItemTransport(menu, ItemTransportFlow.INSERT, wrapper)) {
            ItemStack itemInSlot = menu.getItemInSlot(slot);
            if (itemInSlot == null) {
                menu.replaceExistingItem(slot, stack);
                return null;
            }
            int maxStackSize = itemInSlot.getType().getMaxStackSize();
            int currentAmount = itemInSlot.getAmount();
            if (!smartFill && currentAmount == maxStackSize) continue;

            if (SlimefunUtils.isItemSimilar(itemInSlot, wrapper, true, false)) {
                if (currentAmount < maxStackSize) {
                    int amount = currentAmount + stack.getAmount();
                    itemInSlot.setAmount(Math.min(amount, maxStackSize));
                    if (amount > maxStackSize) {
                        stack.setAmount(amount - maxStackSize);
                    } else {
                        stack = null;
                    }
                    menu.replaceExistingItem(slot, itemInSlot);
                    return stack;
                } else if (smartFill) {
                    return stack;
                }
            }
        }
        return stack;
    }

    @Nullable private static ItemStack insertIntoVanillaInventory(@Nonnull ItemStack stack, @Nonnull ItemStackWrapper wrapper, boolean smartFill, @Nonnull Inventory inv) {
        if (!InvUtils.isItemAllowed(stack.getType(), inv.getType())) return stack;
        ItemStack[] contents = inv.getContents();
        int[] range = getInputSlotRange(inv, stack);

        for (int slot = range[0]; slot < range[1]; slot++) {
            ItemStack itemInSlot = contents[slot];
            if (itemInSlot == null) {
                inv.setItem(slot, stack);
                return null;
            } else {
                int currentAmount = itemInSlot.getAmount();
                int maxStackSize = itemInSlot.getType().getMaxStackSize();
                if (!smartFill && currentAmount == maxStackSize) continue;

                if (SlimefunUtils.isItemSimilar(itemInSlot, wrapper, true, false)) {
                    if (currentAmount < maxStackSize) {
                        int amount = currentAmount + stack.getAmount();
                        if (amount > maxStackSize) {
                            stack.setAmount(amount - maxStackSize);
                            itemInSlot.setAmount(maxStackSize);
                            return stack;
                        } else {
                            itemInSlot.setAmount(amount);
                            return null;
                        }
                    } else if (smartFill) {
                        return stack;
                    }
                }
            }
        }
        return stack;
    }

    @Nullable static DirtyChestMenu getChestMenu(@Nonnull Block block) {
        return StorageCacheUtils.getMenu(block.getLocation());
    }

    static boolean matchesFilter(@Nonnull AbstractItemNetwork network, @Nonnull Block node, @Nullable ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return false;
        return network.getItemFilter(node).test(item);
    }

    private static boolean isSmeltable(@Nullable ItemStack stack, boolean lazy) {
        if (lazy) return stack != null && Tag.LOGS.isTagged(stack.getType());
        return Slimefun.getMinecraftRecipeService().isSmeltable(stack);
    }

    private static boolean isPotion(@Nullable ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        return type == Material.POTION || type == Material.SPLASH_POTION || type == Material.LINGERING_POTION;
    }

    @Nonnull public static int[] getFilteringSlots() { return FILTER_SLOTS; }
}