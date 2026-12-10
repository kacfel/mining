package com.example.miningtracker.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Handles atomic JSON persistence for total mined blocks and synced sack gemstones
 * in {@code config/miningtracker/mining_stats.json}.
 */
public final class StatsStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path statsPath;
    private final Path tempPath;
    private final Path backupPath;
    private final Object ioLock = new Object();
    private final ExecutorService executor;

    public StatsStorage() {
        Path modConfigDir = FabricLoader.getInstance().getConfigDir().resolve("miningtracker");
        this.statsPath = modConfigDir.resolve("mining_stats.json");
        this.tempPath = modConfigDir.resolve("mining_stats.json.tmp");
        this.backupPath = modConfigDir.resolve("mining_stats.json.bak");
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "miningtracker-stats-io");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Loads persisted stats from disk. If the file is corrupted, backs it up to {@code .bak}
     * and resets the counters.
     */
    public StatsData load() {
        synchronized (ioLock) {
            ensureDirectoryExists();
            if (!Files.exists(statsPath)) {
                StatsData empty = new StatsData(0L, -1L);
                saveSync(empty.totalBlocksMined, empty.sackGemstonesRough);
                return empty;
            }

            try {
                String content = Files.readString(statsPath, StandardCharsets.UTF_8);
                StatsData data = GSON.fromJson(content, StatsData.class);
                if (data == null || data.totalBlocksMined < 0L) {
                    throw new JsonParseException("Invalid or negative totalBlocksMined in stats file");
                }
                if (data.sackGemstonesRough < -1L) {
                    data.sackGemstonesRough = -1L;
                }
                return data;
            } catch (IOException | JsonParseException e) {
                LOGGER.error("Uszkodzony plik statystyk {}. Tworze kopie zapasowa i resetuje licznik.", statsPath, e);
                backupCorruptedFile();
                StatsData empty = new StatsData(0L, -1L);
                saveSync(empty.totalBlocksMined, empty.sackGemstonesRough);
                return empty;
            }
        }
    }

    /**
     * Atomically writes {@code totalBlocksMined} and {@code sackGemstonesRough} to disk on the calling thread.
     */
    public boolean saveSync(long totalBlocksMined, long sackGemstonesRough) {
        synchronized (ioLock) {
            ensureDirectoryExists();
            StatsData data = new StatsData(Math.max(0L, totalBlocksMined), Math.max(-1L, sackGemstonesRough));
            try {
                Files.writeString(tempPath, GSON.toJson(data), StandardCharsets.UTF_8);
                try {
                    Files.move(tempPath, statsPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tempPath, statsPath, StandardCopyOption.REPLACE_EXISTING);
                }
                return true;
            } catch (IOException e) {
                LOGGER.error("Nie udalo sie zapisac statystyk kopania do {}", statsPath, e);
                return false;
            }
        }
    }

    /**
     * Schedules an atomic background write on the dedicated I/O thread.
     */
    public void saveAsync(long totalBlocksMined, long sackGemstonesRough, Runnable onFailure) {
        if (executor.isShutdown()) {
            if (!saveSync(totalBlocksMined, sackGemstonesRough) && onFailure != null) {
                onFailure.run();
            }
            return;
        }

        executor.execute(() -> {
            if (!saveSync(totalBlocksMined, sackGemstonesRough) && onFailure != null) {
                onFailure.run();
            }
        });
    }

    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }

    private void ensureDirectoryExists() {
        Path parent = statsPath.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                LOGGER.error("Nie udalo sie utworzyc katalogu {}", parent, e);
            }
        }
    }

    private void backupCorruptedFile() {
        try {
            if (Files.exists(statsPath)) {
                Files.copy(statsPath, backupPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie utworzyc kopii zapasowej {}", backupPath, e);
        }
    }

    public static final class StatsData {
        public long totalBlocksMined;
        public long sackGemstonesRough = -1L;

        @SuppressWarnings("unused")
        public StatsData() {
        }

        public StatsData(long totalBlocksMined, long sackGemstonesRough) {
            this.totalBlocksMined = totalBlocksMined;
            this.sackGemstonesRough = sackGemstonesRough;
        }
    }
}
