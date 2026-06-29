package io.github.thebusybiscuit.slimefun4.core.networks.cargo;

public final class CargoMetrics {

    private static final double SMOOTHING = 0.1D;
    private static final int NO_DATA = -1;

    private volatile int lastRunMillis = NO_DATA;
    private volatile int averageRunMillis = NO_DATA;
    private volatile int lastProcessedNodes;
    private volatile int lastTotalNodes;
    private volatile boolean lastRunCompleted;

    public void recordRun(long elapsedMillis, int processedNodes, int totalNodes, boolean completed) {
        int boundedElapsed = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, elapsedMillis));

        lastRunMillis = boundedElapsed;
        lastProcessedNodes = Math.max(0, processedNodes);
        lastTotalNodes = Math.max(0, totalNodes);
        lastRunCompleted = completed;

        if (averageRunMillis == NO_DATA) {
            averageRunMillis = boundedElapsed;
        } else {
            averageRunMillis = (int) Math.round((averageRunMillis * (1.0D - SMOOTHING)) + (boundedElapsed * SMOOTHING));
        }
    }

    public int getCargoSpt() {
        return averageRunMillis;
    }

    public int getLastRunMillis() {
        return lastRunMillis;
    }

    public int getLastProcessedNodes() {
        return lastProcessedNodes;
    }

    public int getLastTotalNodes() {
        return lastTotalNodes;
    }

    public boolean wasLastRunCompleted() {
        return lastRunCompleted;
    }
}