package io.github.thebusybiscuit.slimefun4.implementation.listeners;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.tasks.armor.RadiationTask;
import io.github.thebusybiscuit.slimefun4.implementation.tasks.armor.SlimefunArmorTask;
import io.github.thebusybiscuit.slimefun4.implementation.tasks.armor.SolarHelmetTask;
import javax.annotation.Nonnull;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class ArmorListener implements Listener {

    public ArmorListener(@Nonnull Slimefun plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmorChange(PlayerArmorChangeEvent e) {
        Bukkit.getScheduler()
                .runTaskLater(
                        Slimefun.instance(),
                        () -> {
                            if (e.getPlayer().isOnline() && !e.getPlayer().isDead()) {
                                SlimefunArmorTask.checkPlayerInstantly(e.getPlayer());
                                RadiationTask.checkPlayerInstantly(e.getPlayer());
                                SolarHelmetTask.checkPlayerInstantly(e.getPlayer());
                            }
                        },
                        1L);
    }
}
