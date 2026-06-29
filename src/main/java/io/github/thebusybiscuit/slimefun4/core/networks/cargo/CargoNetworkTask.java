package io.github.thebusybiscuit.slimefun4.core.networks.cargo;

import com.Zrips.CMI.CMI;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.bakedlibs.dough.blocks.BlockPosition;
import io.github.thebusybiscuit.slimefun4.api.items.ItemSpawnReason;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.networks.NetworkManager;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun4.utils.SlimefunUtils;
import io.github.thebusybiscuit.slimefun4.utils.itemstack.ItemStackWrapper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import me.mrCookieSlime.Slimefun.api.inventory.DirtyChestMenu;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * The {@link CargoNetworkTask} is the actual {@link Runnable} responsible for moving {@link ItemStack ItemStacks}
 * around the {@link CargoNet}.
 *
 * Inbefore this was just a method in the {@link CargoNet} class.
 * However for aesthetic reasons but mainly to prevent the Cargo Task from showing up as
 * "lambda:xyz-123" in timing reports... this was moved.
 *
 * @see CargoNet
 * @see CargoUtils
 * @see AbstractItemNetwork
 *
 */
class CargoNetworkTask implements Runnable {

    private static final Map<Location, Integer> PROGRESS_TRACKER = new ConcurrentHashMap<>();

    private final NetworkManager manager;
    private final CargoNet network;
    private final Map<Location, Inventory> inventories = new HashMap<>();

    private final Map<Location, Integer> inputs;
    private final Map<Integer, List<Location>> outputs;

    @ParametersAreNonnullByDefault
    CargoNetworkTask(CargoNet network, Map<Location, Integer> inputs, Map<Integer, List<Location>> outputs) {
        this.network = network;
        this.manager = Slimefun.getNetworkManager();

        this.inputs = inputs;
        this.outputs = outputs;
    }

    @Override
    public void run() {
        long timestamp = System.nanoTime();
        long startMillis = System.currentTimeMillis();
        long tickLimit = getTickTimeLimit();

        List<Map.Entry<Location, Integer>> inputList = new ArrayList<>(inputs.entrySet());
        int size = inputList.size();
        Location regulatorLoc = network.getRegulator();
        int processedNodes = 0;

        int startIndex = PROGRESS_TRACKER.getOrDefault(regulatorLoc, 0);
        if (startIndex >= size) {
            startIndex = 0;
        }

        try {
            SlimefunItem inputNode = SlimefunItems.CARGO_INPUT_NODE.getItem();

            for (int j = startIndex; j < size; j++) {
                Map.Entry<Location, Integer> entry = inputList.get(j);
                long nodeTimestamp = System.nanoTime();
                Location input = entry.getKey();
                Optional<Block> attachedBlock = network.getAttachedBlock(input);

                attachedBlock.ifPresent(block -> routeItems(input, block, entry.getValue(), outputs));
                processedNodes++;

                timestamp += Slimefun.getProfiler().closeEntry(entry.getKey(), inputNode, nodeTimestamp);

                if (System.currentTimeMillis() - startMillis >= tickLimit) {
                    PROGRESS_TRACKER.put(regulatorLoc, j + 1);
                    Slimefun.getProfiler()
                        .closeEntry(network.getRegulator(), SlimefunItems.CARGO_MANAGER.getItem(), timestamp);
                    Slimefun.getCargoMetrics()
                        .recordRun(System.currentTimeMillis() - startMillis, processedNodes, size, false);
                    return;
                }
            }

            PROGRESS_TRACKER.remove(regulatorLoc);
            Slimefun.getCargoMetrics().recordRun(System.currentTimeMillis() - startMillis, processedNodes, size, true);

        } catch (Exception | LinkageError x) {
            PROGRESS_TRACKER.remove(regulatorLoc);
            Slimefun.getCargoMetrics().recordRun(System.currentTimeMillis() - startMillis, processedNodes, size, false);
            Slimefun.logger()
                .log(Level.SEVERE, x, () -> "在運行物流網路時捕獲到異常 @ " + new BlockPosition(network.getRegulator()));
        }

        // Submit a timings report
        Slimefun.getProfiler().closeEntry(network.getRegulator(), SlimefunItems.CARGO_MANAGER.getItem(), timestamp);
    }

    public long getTickTimeLimit() {
        double tps = 20.0;
        try {
            tps = CMI.getInstance().getLagMeter().getTPS(100);
        } catch (Exception ignored) {
        }

        double avgTickTime = 20.0;
        try {
            avgTickTime = Bukkit.getServer().getAverageTickTime();
        } catch (NoSuchMethodError | Exception ignored) {
        }

        if (tps <= 16.5 || avgTickTime >= 50.0) {
            return 1L;
        } else if (tps <= 17.5 || avgTickTime >= 48.0) {
            return 2L;
        } else if (tps <= 18.5 || avgTickTime >= 45.0) {
            return 3L;
        } else if (tps <= 19.5 || avgTickTime >= 40.0) {
            return 4L;
        }
        return 12L;
    }

    @ParametersAreNonnullByDefault
    private void routeItems(
        Location inputNode, Block inputTarget, int frequency, Map<Integer, List<Location>> outputNodes) {

        List<ItemStackAndInteger> bouncedItems = new ArrayList<>();

        while (true) {
            ItemStackAndInteger slot = CargoUtils.withdraw(network, inventories, inputNode.getBlock(), inputTarget);

            if (slot == null) {
                break;
            }

            ItemStack stack = slot.getItem();
            int previousSlot = slot.getInt();
            List<Location> destinations = outputNodes.get(frequency);

            if (destinations != null) {
                stack = distributeItem(stack, inputNode, destinations);
            }

            if (stack != null) {
                bouncedItems.add(new ItemStackAndInteger(stack, previousSlot));
            } else {
                break;
            }
        }

        for (ItemStackAndInteger bounced : bouncedItems) {
            insertItem(inputTarget, bounced.getInt(), bounced.getItem());
        }
    }

    @ParametersAreNonnullByDefault
    private void insertItem(Block inputTarget, int previousSlot, ItemStack item) {
        Inventory inv = inventories.get(inputTarget.getLocation());

        if (inv != null) {
            // Check if the original slot hasn't been occupied in the meantime
            if (inv.getItem(previousSlot) == null) {
                inv.setItem(previousSlot, item);
            } else {
                // Try to add the item into another available slot then
                ItemStack rest = inv.addItem(item).get(0);

                if (rest != null && !manager.isItemDeletionEnabled()) {
                    // If the item still couldn't be inserted, simply drop it on the ground
                    SlimefunUtils.spawnItem(
                        inputTarget.getLocation().add(0, 1, 0), rest, ItemSpawnReason.CARGO_OVERFLOW);
                }
            }
        } else {
            DirtyChestMenu menu = CargoUtils.getChestMenu(inputTarget);

            if (menu != null) {
                if (menu.getItemInSlot(previousSlot) == null) {
                    menu.replaceExistingItem(previousSlot, item);
                } else if (!manager.isItemDeletionEnabled()) {
                    SlimefunUtils.spawnItem(
                        inputTarget.getLocation().add(0, 1, 0), item, ItemSpawnReason.CARGO_OVERFLOW);
                }
            }
        }
    }

    @Nullable @ParametersAreNonnullByDefault
    private ItemStack distributeItem(ItemStack stack, Location inputNode, List<Location> outputNodes) {
        ItemStack item = stack;

        var blockData = StorageCacheUtils.getBlock(inputNode);
        boolean roundrobin = Objects.equals(blockData.getData("round-robin"), "true");
        boolean smartFill = Objects.equals(blockData.getData("smart-fill"), "true");

        int index = 0;
        Collection<Location> destinations;
        if (roundrobin) {
            // The current round-robin index of the (unsorted) outputNodes list,
            // or the index at which to start searching for valid output nodes
            index = network.roundRobin.getOrDefault(inputNode, 0);
            // Use an ArrayDeque to perform round-robin sorting
            // Since the impl for roundRobinSort just does Deque.addLast(Deque#removeFirst)
            // An ArrayDequeue is preferable as opposed to a LinkedList:
            // - The number of elements does not change.
            // - ArrayDequeue has better iterative performance
            Deque<Location> tempDestinations = new ArrayDeque<>(outputNodes);
            roundRobinSort(index, tempDestinations);
            destinations = tempDestinations;
        } else {
            // Using an ArrayList here since we won't need to sort the destinations
            // The ArrayList has the best performance for iteration bar a primitive array
            destinations = new ArrayList<>(outputNodes);
        }

        for (Location output : destinations) {
            Optional<Block> target = network.getAttachedBlock(output);

            if (target.isPresent()) {
                ItemStackWrapper wrapper = ItemStackWrapper.wrap(item);
                item = CargoUtils.insert(
                    network, inventories, output.getBlock(), target.get(), smartFill, item, wrapper);

                if (item == null) {
                    if (roundrobin) {
                        // The output was valid, set the round robin index to the node after this one
                        network.roundRobin.put(inputNode, (index + 1) % outputNodes.size());
                    }
                    break;
                }
            }
            index++;
        }

        return item;
    }

    /**
     * This method sorts a given {@link Deque} of output node locations using a semi-accurate
     * round-robin method.
     *
     * @param index
     *            The round-robin index of the input node
     * @param outputNodes
     *            A {@link Deque} of {@link Location Locations} of the output nodes
     */
    private void roundRobinSort(int index, Deque<Location> outputNodes) {
        if (index < outputNodes.size()) {
            // Not ideal but actually not bad performance-wise over more elegant alternatives
            for (int i = 0; i < index; i++) {
                Location temp = outputNodes.removeFirst();
                outputNodes.add(temp);
            }
        }
    }
}