package com.example.miningtracker.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores completed mining session snapshots at {@code config/miningtracker/session_history.json}.
 */
public final class SessionHistoryStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<SessionRecord>>() {}.getType();
    private static final int MAX_RECORDS = 30;

    private static SessionHistoryStorage instance;

    private final Path historyPath;
    private final List<SessionRecord> records = new ArrayList<>();

    private SessionHistoryStorage() {
        this.historyPath = FabricLoader.getInstance()
                .getConfigDir()
                .resolve("miningtracker")
                .resolve("session_history.json");
        load();
    }

    public static synchronized SessionHistoryStorage getInstance() {
        if (instance == null) {
            instance = new SessionHistoryStorage();
        }
        return instance;
    }

    public synchronized void load() {
        records.clear();
        if (!Files.exists(historyPath)) {
            return;
        }
        try {
            String content = Files.readString(historyPath, StandardCharsets.UTF_8);
            List<SessionRecord> parsed = GSON.fromJson(content, LIST_TYPE);
            if (parsed != null) {
                records.addAll(parsed);
            }
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Nie udalo sie wczytac historii sesji {}", historyPath, e);
        }
    }

    public synchronized void addRecord(SessionRecord record) {
        if (record == null || record.blocksMined < 25L) {
            return;
        }
        records.add(0, record);
        while (records.size() > MAX_RECORDS) {
            records.remove(records.size() - 1);
        }
        save();
    }

    public synchronized List<SessionRecord> getRecent(int limit) {
        int count = Math.min(limit, records.size());
        return List.copyOf(records.subList(0, count));
    }

    public synchronized void clear() {
        records.clear();
        save();
    }

    private void save() {
        try {
            Path parent = historyPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = historyPath.resolveSibling("session_history.json.tmp");
            Files.writeString(tmp, GSON.toJson(records), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, historyPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, historyPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie zapisac historii sesji {}", historyPath, e);
        }
    }

    public static final class SessionRecord {
        public long timestampMs;
        public long durationSec;
        public long blocksMined;
        public double bph;
        public long coinsEarned;
        public long pristineProcs;
        public String area;

        @SuppressWarnings("unused")
        public SessionRecord() {
        }

        public SessionRecord(
                long timestampMs,
                long durationSec,
                long blocksMined,
                double bph,
                long coinsEarned,
                long pristineProcs,
                String area
        ) {
            this.timestampMs = timestampMs;
            this.durationSec = durationSec;
            this.blocksMined = blocksMined;
            this.bph = bph;
            this.coinsEarned = coinsEarned;
            this.pristineProcs = pristineProcs;
            this.area = area != null ? area : "";
        }
    }
}
