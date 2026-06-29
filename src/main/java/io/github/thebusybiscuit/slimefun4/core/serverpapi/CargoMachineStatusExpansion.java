package io.github.thebusybiscuit.slimefun4.core.serverpapi;

import com.Zrips.CMI.CMI;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class CargoMachineStatusExpansion extends PlaceholderExpansion {

    private long lastCheckTime = 0;
    private double cachedMachineEfficiency = 0.5;
    private double cachedCargoEfficiency = 0.5;

    @Override
    public boolean canRegister() {
        return Bukkit.getPluginManager().getPlugin("Slimefun") != null
            && Bukkit.getPluginManager().getPlugin("CMI") != null;
    }

    @Override
    public String getAuthor() {
        return "Liorx";
    }

    @Override
    public String getIdentifier() {
        return "networks";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }

    private void updateDataCache() {
        long now = System.currentTimeMillis();

        if (now - lastCheckTime < 1000) {
            return;
        }
        lastCheckTime = now;

        double currentTps = 20.0;
        try {
            currentTps = CMI.getInstance().getLagMeter().getTPS(100);
            if (currentTps > 20.0) currentTps = 20.0;
            if (currentTps <= 0.1) currentTps = 0.1;
        } catch (Exception ignored) {
        }

        int machineTickRate = 10;
        try {
            machineTickRate = Slimefun.getTickerTask().getTickRate();
        } catch (Exception ignored) {
        }

        int cargoTickRate = 10;

        this.cachedCargoEfficiency = cargoTickRate / currentTps;
        this.cachedMachineEfficiency = machineTickRate / currentTps;
    }

    @Override
    public String onPlaceholderRequest(Player player, String identifier) {
        updateDataCache();

        // 物流效率: %networks_cargo%
        if (identifier.equalsIgnoreCase("cargo")) {
            return String.format("%.0f", cachedCargoEfficiency);
        }
        // 機器效率: %networks_machine%
        if (identifier.equalsIgnoreCase("machine")) {
            return String.format("%.0f", cachedMachineEfficiency);
        }
        return null;
    }
}
