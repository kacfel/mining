package com.example.miningtracker.tracking;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.storage.StatsStorage;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Manages mining counters, active mining stopwatch with AFK gap filtering, BPH prediction, and persistence triggers.
 */
public final class MiningTrackerManager {
    private static final long AFK_REACTION_TIME_MS = 250L;
    private static final long WARMUP_TIME_MS = 5_000L;
    private static final long AUTO_SAVE_INTERVAL_MS = 5L * 60L * 1_000L;

    private static MiningTrackerManager instance;

    private final MiningTrackerConfig config;
    private final StatsStorage storage;

    private long totalBlocksMined;
    private long sessionBlocksMined;
    private long activeMiningTimeMs;
    private long lastBreakTimestamp;
    private boolean dirty;
    private long lastAutoSaveTimestampMs;
    private long revision;

    private MiningTrackerManager(MiningTrackerConfig config, StatsStorage storage) {
        this.config = config;
        this.storage = storage;
        this.lastAutoSaveTimestampMs = System.currentTimeMillis();
    }

    public static synchronized MiningTrackerManager initialize(MiningTrackerConfig config, StatsStorage storage) {
        if (instance == null) {
            instance = new MiningTrackerManager(config, storage);
        }
        return instance;
    }

    public static synchronized MiningTrackerManager getInstance() {
        if (instance == null) {
            instance = new MiningTrackerManager(MiningTrackerConfig.getInstance(), new StatsStorage());
        }
        return instance;
    }

    /**
     * Loads persistent statistics from disk when the client starts.
     */
    public synchronized void loadFromStorage() {
        this.totalBlocksMined = storage.load();
        this.dirty = false;
        this.lastAutoSaveTimestampMs = System.currentTimeMillis();
        this.revision++;
    }

    /**
     * Records a locally broken block if it passes air/fluid and optional mining-tool filters.
     */
    public synchronized void onBlockBroken(LocalPlayer player, BlockState state) {
        if (player == null || state == null) {
            return;
        }
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return;
        }
        if (config.isRequireMiningTool() && !isMiningTool(player.getMainHandItem())) {
            return;
        }

        long now = System.currentTimeMillis();
        if (lastBreakTimestamp > 0L) {
            long delta = Math.max(0L, now - lastBreakTimestamp);
            if (delta <= config.getIdleThresholdMs()) {
                activeMiningTimeMs += delta;
            } else {
                activeMiningTimeMs += AFK_REACTION_TIME_MS;
            }
        } else {
            activeMiningTimeMs += AFK_REACTION_TIME_MS;
        }

        lastBreakTimestamp = now;
        sessionBlocksMined++;
        totalBlocksMined++;
        dirty = true;
        revision++;
    }

    /**
     * Checks whether an item is considered a mining tool using DataComponents or vanilla tool tags.
     */
    public static boolean isMiningTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.has(DataComponents.TOOL)
                || stack.is(ItemTags.PICKAXES)
                || stack.is(ItemTags.SHOVELS)
                || stack.is(ItemTags.AXES);
    }

    /**
     * Resets only the current session counter and active mining stopwatch.
     */
    public synchronized void resetSession() {
        sessionBlocksMined = 0L;
        activeMiningTimeMs = 0L;
        lastBreakTimestamp = 0L;
        revision++;
    }

    /**
     * Resets the persistent total block counter to zero and overwrites the JSON file immediately.
     */
    public synchronized void resetTotalAndSave() {
        totalBlocksMined = 0L;
        dirty = false;
        lastAutoSaveTimestampMs = System.currentTimeMillis();
        revision++;
        if (!storage.saveSync(0L)) {
            dirty = true;
        }
    }

    /**
     * Triggers an asynchronous auto-save every 5 minutes if there are unsaved changes.
     */
    public synchronized void tickAutoSave() {
        if (!dirty) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAutoSaveTimestampMs < AUTO_SAVE_INTERVAL_MS) {
            return;
        }

        long snapshotTotal = totalBlocksMined;
        dirty = false;
        lastAutoSaveTimestampMs = now;
        storage.saveAsync(snapshotTotal, this::markDirty);
    }

    /**
     * Synchronously flushes any dirty stats to disk (used on disconnect and client shutdown).
     */
    public synchronized void forceSaveSync() {
        if (!dirty) {
            return;
        }
        if (storage.saveSync(totalBlocksMined)) {
            dirty = false;
            lastAutoSaveTimestampMs = System.currentTimeMillis();
        }
    }

    public synchronized void shutdown() {
        forceSaveSync();
        storage.shutdown();
    }

    private synchronized void markDirty() {
        this.dirty = true;
    }

    public synchronized Snapshot getSnapshot() {
        boolean warmupComplete = activeMiningTimeMs >= WARMUP_TIME_MS;
        double bph = (warmupComplete && activeMiningTimeMs > 0L)
                ? (sessionBlocksMined / (double) activeMiningTimeMs) * 3_600_000.0
                : 0.0;
        return new Snapshot(sessionBlocksMined, totalBlocksMined, activeMiningTimeMs, warmupComplete, bph, revision);
    }

    public synchronized long getRevision() {
        return revision;
    }

    public record Snapshot(
            long sessionBlocksMined,
            long totalBlocksMined,
            long activeMiningTimeMs,
            boolean warmupComplete,
            double bph,
            long revision
    ) {
    }
}
