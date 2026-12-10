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
 * Handles atomic JSON persistence for total mined blocks in {@code config/miningtracker/mining_stats.json}.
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
     * Loads {@code totalBlocksMined} from disk. If the file is corrupted, backs it up to {@code .bak}
     * and resets the counter to {@code 0}.
     */
    public long load() {
        synchronized (ioLock) {
            ensureDirectoryExists();
            if (!Files.exists(statsPath)) {
                saveSync(0L);
                return 0L;
            }

            try {
                String content = Files.readString(statsPath, StandardCharsets.UTF_8);
                StatsData data = GSON.fromJson(content, StatsData.class);
                if (data == null || data.totalBlocksMined < 0L) {
                    throw new JsonParseException("Invalid or negative totalBlocksMined in stats file");
                }
                return data.totalBlocksMined;
            } catch (IOException | JsonParseException e) {
                LOGGER.error("Uszkodzony plik statystyk {}. Tworze kopie zapasowa i resetuje licznik.", statsPath, e);
                backupCorruptedFile();
                saveSync(0L);
                return 0L;
            }
        }
    }

    /**
     * Atomically writes {@code totalBlocksMined} to disk on the calling thread.
     *
     * @return {@code true} if the write succeeded.
     */
    public boolean saveSync(long totalBlocksMined) {
        synchronized (ioLock) {
            ensureDirectoryExists();
            StatsData data = new StatsData(Math.max(0L, totalBlocksMined));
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
    public void saveAsync(long totalBlocksMined, Runnable onFailure) {
        if (executor.isShutdown()) {
            if (!saveSync(totalBlocksMined) && onFailure != null) {
                onFailure.run();
            }
            return;
        }

        executor.execute(() -> {
            if (!saveSync(totalBlocksMined) && onFailure != null) {
                onFailure.run();
            }
        });
    }

    /**
     * Gracefully stops the background I/O executor after pending writes finish.
     */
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

    private static final class StatsData {
        long totalBlocksMined;

        @SuppressWarnings("unused")
        StatsData() {
        }

        StatsData(long totalBlocksMined) {
            this.totalBlocksMined = totalBlocksMined;
        }
    }
}
