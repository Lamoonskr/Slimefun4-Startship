package io.github.thebusybiscuit.slimefun4.implementation.items.tools;

import io.github.bakedlibs.dough.protection.Interaction;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.EnergyNetComponent;
import io.github.thebusybiscuit.slimefun4.core.attributes.NotPlaceable;
import io.github.thebusybiscuit.slimefun4.core.handlers.ItemUseHandler;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.SimpleSlimefunItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nonnull;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachment;

public final class Wrench extends SimpleSlimefunItem<ItemUseHandler> implements NotPlaceable, Listener {

    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, PermissionAttachment> tempPerms = new HashMap<>();

    private static final long COOLDOWN_TIME = 50;

    public Wrench(ItemGroup category, SlimefunItemStack item, RecipeType type, ItemStack[] recipe) {
        super(category, item, type, recipe);

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setUnbreakable(true);
            item.setItemMeta(meta);
        }

        Bukkit.getPluginManager().registerEvents(this, Slimefun.instance());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArmorStandInteract(PlayerInteractAtEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!(e.getRightClicked() instanceof ArmorStand)) return;

        Player p = e.getPlayer();
        if (!p.isSneaking()) return;

        SlimefunItem item = SlimefunItem.getByItem(p.getInventory().getItemInMainHand());
        if (item == null || !item.getId().equals(this.getId())) return;

        if (this.tempPerms.containsKey(p.getUniqueId())) return;

        PermissionAttachment attachment = p.addAttachment(Slimefun.instance());

        attachment.setPermission("cmi.command.armorstand", true);
        attachment.setPermission("cmi.command.armorstand.*", true);
        attachment.setPermission("cmi.command.armorstand.admin", false);
        attachment.setPermission("cmi.command.armorstand.interactable", false);

        this.tempPerms.put(p.getUniqueId(), attachment);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        Player p = (Player) e.getPlayer();

        if (!this.tempPerms.containsKey(p.getUniqueId())) return;

        Bukkit.getScheduler()
                .runTaskLater(
                        Slimefun.instance(),
                        () -> {
                            InventoryType topType =
                                    p.getOpenInventory().getTopInventory().getType();

                            if (topType == InventoryType.CRAFTING || topType == InventoryType.CREATIVE) {

                                PermissionAttachment attachment = this.tempPerms.remove(p.getUniqueId());
                                if (attachment != null) {
                                    try {
                                        p.removeAttachment(attachment);
                                    } catch (Exception ignored) {
                                    }
                                }
                            }
                        },
                        3L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        PermissionAttachment attachment = this.tempPerms.remove(p.getUniqueId());

        if (attachment != null) {
            try {
                p.removeAttachment(attachment);
            } catch (Exception ignored) {
            }
        }
    }

    @Nonnull
    @Override
    public ItemUseHandler getItemHandler() {
        return e -> {
            e.setUseItem(Event.Result.DENY);
            e.setUseBlock(Event.Result.DENY);

            UUID playerId = e.getPlayer().getUniqueId();
            long now = System.currentTimeMillis();
            long lastUse = this.cooldowns.getOrDefault(playerId, 0L);

            if (now - lastUse >= COOLDOWN_TIME) {
                if (e.getClickedBlock().isPresent() && e.getSlimefunBlock().isPresent()) {
                    Block b = e.getClickedBlock().get();
                    SlimefunItem sfItem = e.getSlimefunBlock().get();

                    if (Slimefun.getProtectionManager().hasPermission(e.getPlayer(), b, Interaction.BREAK_BLOCK)
                            && !sfItem.useVanillaBlockBreaking()
                            && (b.getType() == Material.PLAYER_HEAD
                                    || b.getType() == Material.PLAYER_WALL_HEAD
                                    || sfItem instanceof EnergyNetComponent)) {

                        this.cooldowns.put(playerId, now);

                        BlockBreakEvent event = new BlockBreakEvent(b, e.getPlayer());
                        Bukkit.getPluginManager().callEvent(event);

                        if (!event.isCancelled()) {
                            b.setType(Material.AIR);
                        }
                    }
                }
            }
        };
    }
}
