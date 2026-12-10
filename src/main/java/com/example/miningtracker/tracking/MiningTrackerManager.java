package com.example.miningtracker.tracking;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.storage.SessionHistoryStorage;
import com.example.miningtracker.storage.StatsStorage;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Manages mining counters, Hypixel SkyBlock custom-mining packet detection,
 * gemstone sack total tracking, AFK-filtered active stopwatch, BPH prediction, and persistence triggers.
 */
public final class MiningTrackerManager {
    private static final long AFK_REACTION_TIME_MS = 250L;
    private static final long WARMUP_TIME_MS = 5_000L;
    private static final long AUTO_SAVE_INTERVAL_MS = 5L * 60L * 1_000L;
    private static final long TARGET_ATTRIBUTION_WINDOW_MS = 2_500L;
    private static final long SPREAD_ATTRIBUTION_WINDOW_MS = 1_500L;
    private static final long DEDUPLICATION_WINDOW_MS = 350L;
    private static final long WORLD_JOIN_GRACE_MS = 1_500L;
    private static final double MAX_SPREAD_DISTANCE_SQ = 64.0;

    private static MiningTrackerManager instance;

    private final MiningTrackerConfig config;
    private final StatsStorage storage;
    private final Map<BlockPos, Long> recentlyCountedPositions = new LinkedHashMap<>();

    private long totalBlocksMined;
    private long sessionBlocksMined;
    private long activeMiningTimeMs;
    private long lastBreakTimestamp;
    private long sackGemstonesRough = -1L;
    private long sessionSackGemstonesGained = 0L;
    private boolean dirty;
    private long lastAutoSaveTimestampMs;
    private long revision;

    private BlockPos lastTargetedMiningPos;
    private long lastTargetedMiningTimestampMs;
    private long lastMiningInputTimestampMs;
    private long worldJoinTimestampMs;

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

    public synchronized void loadFromStorage() {
        StatsStorage.StatsData data = storage.load();
        this.totalBlocksMined = data.totalBlocksMined;
        this.sackGemstonesRough = data.sackGemstonesRough;
        this.dirty = false;
        this.lastAutoSaveTimestampMs = System.currentTimeMillis();
        this.revision++;
    }

    public synchronized void onWorldJoin() {
        this.lastTargetedMiningPos = null;
        this.lastTargetedMiningTimestampMs = 0L;
        this.lastMiningInputTimestampMs = 0L;
        this.recentlyCountedPositions.clear();
        this.worldJoinTimestampMs = System.currentTimeMillis();
    }

    public synchronized void recordMiningAttempt(BlockPos pos) {
        long now = System.currentTimeMillis();
        this.lastMiningInputTimestampMs = now;
        if (pos != null) {
            this.lastTargetedMiningPos = pos.immutable();
            this.lastTargetedMiningTimestampMs = now;
        }
    }

    public synchronized void recordToolSwing(ItemStack mainHand) {
        if (isMiningTool(mainHand)) {
            this.lastMiningInputTimestampMs = System.currentTimeMillis();
        }
    }

    /**
     * Updates the exact Gemstone Sack rough-equivalent total when the user opens the Gemstone Sack GUI.
     */
    public synchronized void syncSackGemstones(long totalRough) {
        long clamped = Math.max(0L, totalRough);
        if (this.sackGemstonesRough != clamped) {
            this.sackGemstonesRough = clamped;
            this.dirty = true;
            this.revision++;
        }
    }

    /**
     * Applies a live gemstone delta parsed from Hypixel {@code [Sacks]} chat hover tooltips.
     */
    public synchronized void addSackGemstonesDelta(long deltaRough) {
        if (deltaRough == 0L) {
            return;
        }
        if (deltaRough > 0L) {
            this.sessionSackGemstonesGained += deltaRough;
        }
        if (this.sackGemstonesRough >= 0L) {
            this.sackGemstonesRough = Math.max(0L, this.sackGemstonesRough + deltaRough);
            this.dirty = true;
        }
        this.revision++;
    }

    public synchronized void onLocalBlockBroken(LocalPlayer player, BlockPos pos, BlockState state) {
        if (player == null || pos == null || state == null) {
            return;
        }
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return;
        }
        if (config.isRequireMiningTool() && !isMiningTool(player.getMainHandItem())) {
            return;
        }

        long now = System.currentTimeMillis();
        if (wasRecentlyCounted(pos, now)) {
            return;
        }
        markRecentlyCounted(pos, now);
        recordBreak(now);
    }

    public synchronized void onServerBlockUpdate(LocalPlayer player, BlockPos pos, BlockState oldState, BlockState newState) {
        if (!config.isHypixelMode() || player == null || pos == null || oldState == null || newState == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - worldJoinTimestampMs < WORLD_JOIN_GRACE_MS) {
            return;
        }
        if (oldState.equals(newState)) {
            return;
        }
        if (oldState.isAir()
                || !oldState.getFluidState().isEmpty()
                || oldState.is(Blocks.BEDROCK)
                || oldState.is(Blocks.BARRIER)) {
            return;
        }
        if (!isDepletedState(oldState, newState)) {
            return;
        }
        if (config.isRequireMiningTool() && !isMiningTool(player.getMainHandItem())) {
            return;
        }
        if (!isAttributedToPlayer(player, pos, now)) {
            return;
        }
        if (wasRecentlyCounted(pos, now)) {
            return;
        }

        markRecentlyCounted(pos, now);
        recordBreak(now);
    }

    private static boolean isDepletedState(BlockState oldState, BlockState newState) {
        if (newState.isAir() || newState.is(Blocks.BEDROCK)) {
            return true;
        }
        if (newState.is(Blocks.COBBLESTONE) || newState.is(Blocks.STONE)) {
            return !oldState.is(Blocks.COBBLESTONE)
                    && !oldState.is(Blocks.STONE)
                    && (oldState.is(Blocks.POLISHED_DIORITE) || isOreLikeBlock(oldState));
        }
        return false;
    }

    private static boolean isOreLikeBlock(BlockState state) {
        return state.is(Blocks.COAL_ORE)
                || state.is(Blocks.DEEPSLATE_COAL_ORE)
                || state.is(Blocks.IRON_ORE)
                || state.is(Blocks.DEEPSLATE_IRON_ORE)
                || state.is(Blocks.COPPER_ORE)
                || state.is(Blocks.DEEPSLATE_COPPER_ORE)
                || state.is(Blocks.GOLD_ORE)
                || state.is(Blocks.DEEPSLATE_GOLD_ORE)
                || state.is(Blocks.NETHER_GOLD_ORE)
                || state.is(Blocks.REDSTONE_ORE)
                || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || state.is(Blocks.LAPIS_ORE)
                || state.is(Blocks.DEEPSLATE_LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE)
                || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                || state.is(Blocks.EMERALD_ORE)
                || state.is(Blocks.DEEPSLATE_EMERALD_ORE)
                || state.is(Blocks.NETHER_QUARTZ_ORE)
                || state.is(Blocks.ANCIENT_DEBRIS)
                || state.is(Blocks.GLOWSTONE)
                || state.is(Blocks.OBSIDIAN);
    }

    private boolean isAttributedToPlayer(LocalPlayer player, BlockPos pos, long now) {
        if (lastTargetedMiningPos != null
                && pos.equals(lastTargetedMiningPos)
                && (now - lastTargetedMiningTimestampMs) <= TARGET_ATTRIBUTION_WINDOW_MS) {
            return true;
        }
        if (!config.isCountMiningSpread()) {
            return false;
        }
        if ((now - lastMiningInputTimestampMs) > SPREAD_ATTRIBUTION_WINDOW_MS) {
            return false;
        }
        double eyeY = player.getY() + player.getEyeHeight();
        return pos.distToCenterSqr(player.getX(), eyeY, player.getZ()) <= MAX_SPREAD_DISTANCE_SQ;
    }

    private boolean wasRecentlyCounted(BlockPos pos, long now) {
        pruneRecentlyCounted(now);
        Long countedAt = recentlyCountedPositions.get(pos);
        return countedAt != null && (now - countedAt) <= DEDUPLICATION_WINDOW_MS;
    }

    private void markRecentlyCounted(BlockPos pos, long now) {
        recentlyCountedPositions.put(pos.immutable(), now);
        if (recentlyCountedPositions.size() > 128) {
            pruneRecentlyCounted(now);
        }
    }

    private void pruneRecentlyCounted(long now) {
        Iterator<Map.Entry<BlockPos, Long>> it = recentlyCountedPositions.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Long> entry = it.next();
            if (now - entry.getValue() > DEDUPLICATION_WINDOW_MS) {
                it.remove();
            } else {
                break;
            }
        }
    }

    private void recordBreak(long now) {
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
        SkyblockMiningStats.getInstance().onBlockMinedInZone();
    }

    public static boolean isMiningTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.has(DataComponents.TOOL)
                || stack.is(ItemTags.PICKAXES)
                || stack.is(ItemTags.SHOVELS)
                || stack.is(ItemTags.AXES);
    }

    public synchronized void resetSession() {
        archiveCurrentSessionIfSignificant();
        sessionBlocksMined = 0L;
        activeMiningTimeMs = 0L;
        lastBreakTimestamp = 0L;
        sessionSackGemstonesGained = 0L;
        revision++;
    }

    private void archiveCurrentSessionIfSignificant() {
        if (sessionBlocksMined < 25L) {
            return;
        }
        Snapshot snap = getSnapshot();
        SkyblockMiningStats.Snapshot sb = SkyblockMiningStats.getInstance().getSnapshot();
        long coins = Math.round(SkyblockMiningStats.computeSessionCoins(snap, sb, config));
        SessionHistoryStorage.getInstance().addRecord(new SessionHistoryStorage.SessionRecord(
                System.currentTimeMillis(),
                snap.activeMiningTimeMs() / 1_000L,
                snap.sessionBlocksMined(),
                snap.bph(),
                coins,
                sb.sessionPristineProcs(),
                sb.areaName()
        ));
    }

    public synchronized void resetTotalAndSave() {
        totalBlocksMined = 0L;
        dirty = false;
        lastAutoSaveTimestampMs = System.currentTimeMillis();
        revision++;
        if (!storage.saveSync(0L, sackGemstonesRough)) {
            dirty = true;
        }
    }

    public synchronized void tickAutoSave() {
        if (!dirty) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAutoSaveTimestampMs < AUTO_SAVE_INTERVAL_MS) {
            return;
        }

        long snapshotTotal = totalBlocksMined;
        long snapshotSack = sackGemstonesRough;
        dirty = false;
        lastAutoSaveTimestampMs = now;
        storage.saveAsync(snapshotTotal, snapshotSack, this::markDirty);
    }

    public synchronized void forceSaveSync() {
        if (!dirty) {
            return;
        }
        if (storage.saveSync(totalBlocksMined, sackGemstonesRough)) {
            dirty = false;
            lastAutoSaveTimestampMs = System.currentTimeMillis();
        }
    }

    public synchronized void shutdown() {
        archiveCurrentSessionIfSignificant();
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
        return new Snapshot(
                sessionBlocksMined,
                totalBlocksMined,
                activeMiningTimeMs,
                warmupComplete,
                bph,
                sackGemstonesRough,
                sessionSackGemstonesGained,
                revision
        );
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
            long sackGemstonesRough,
            long sessionSackGemstonesGained,
            long revision
    ) {
    }
}
