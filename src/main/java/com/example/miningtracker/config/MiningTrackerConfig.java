package com.example.miningtracker.config;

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

/**
 * Persistent client configuration stored at {@code config/miningtracker/config.json}.
 */
public final class MiningTrackerConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("miningtracker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("miningtracker")
            .resolve("config.json");

    public static final int MIN_IDLE_THRESHOLD_MS = 2_000;
    public static final int MAX_IDLE_THRESHOLD_MS = 30_000;
    public static final float MIN_HUD_SCALE = 0.5f;
    public static final float MAX_HUD_SCALE = 2.0f;

    private static MiningTrackerConfig instance;

    private boolean hudEnabled = true;
    private int hudX = 10;
    private int hudY = 10;
    private float hudScale = 1.0f;
    private boolean textShadow = true;
    private boolean drawBackground = true;
    private boolean compactNumbers = false;
    private int idleThresholdMs = 5_000;
    private boolean requireMiningTool = false;
    private boolean hypixelMode = true;
    private boolean countMiningSpread = true;

    private MiningTrackerConfig() {
    }

    public static synchronized MiningTrackerConfig getInstance() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static synchronized MiningTrackerConfig load() {
        MiningTrackerConfig config = new MiningTrackerConfig();
        if (Files.exists(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                MiningTrackerConfig parsed = GSON.fromJson(json, MiningTrackerConfig.class);
                if (parsed != null) {
                    config = parsed;
                }
            } catch (IOException | JsonParseException e) {
                LOGGER.warn("Nie udalo sie wczytac konfiguracji {}, uzywam domyslnych ustawien.", CONFIG_PATH, e);
            }
        }
        config.validate();
        config.save();
        instance = config;
        return config;
    }

    public synchronized void save() {
        validate();
        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempPath = CONFIG_PATH.resolveSibling("config.json.tmp");
            Files.writeString(tempPath, GSON.toJson(this), StandardCharsets.UTF_8);
            try {
                Files.move(tempPath, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempPath, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Nie udalo sie zapisac konfiguracji {}", CONFIG_PATH, e);
        }
    }

    private void validate() {
        hudX = Math.max(0, Math.min(3840, hudX));
        hudY = Math.max(0, Math.min(2160, hudY));
        if (Float.isNaN(hudScale) || Float.isInfinite(hudScale)) {
            hudScale = 1.0f;
        } else {
            hudScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, hudScale));
        }
        idleThresholdMs = Math.max(MIN_IDLE_THRESHOLD_MS, Math.min(MAX_IDLE_THRESHOLD_MS, idleThresholdMs));
    }

    public synchronized boolean isHudEnabled() {
        return hudEnabled;
    }

    public synchronized void setHudEnabled(boolean hudEnabled) {
        this.hudEnabled = hudEnabled;
    }

    public synchronized int getHudX() {
        return hudX;
    }

    public synchronized void setHudX(int hudX) {
        this.hudX = Math.max(0, Math.min(3840, hudX));
    }

    public synchronized int getHudY() {
        return hudY;
    }

    public synchronized void setHudY(int hudY) {
        this.hudY = Math.max(0, Math.min(2160, hudY));
    }

    public synchronized float getHudScale() {
        return hudScale;
    }

    public synchronized void setHudScale(float hudScale) {
        this.hudScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, hudScale));
    }

    public synchronized boolean isTextShadow() {
        return textShadow;
    }

    public synchronized void setTextShadow(boolean textShadow) {
        this.textShadow = textShadow;
    }

    public synchronized boolean isDrawBackground() {
        return drawBackground;
    }

    public synchronized void setDrawBackground(boolean drawBackground) {
        this.drawBackground = drawBackground;
    }

    public synchronized boolean isCompactNumbers() {
        return compactNumbers;
    }

    public synchronized void setCompactNumbers(boolean compactNumbers) {
        this.compactNumbers = compactNumbers;
    }

    public synchronized int getIdleThresholdMs() {
        return idleThresholdMs;
    }

    public synchronized void setIdleThresholdMs(int idleThresholdMs) {
        this.idleThresholdMs = Math.max(MIN_IDLE_THRESHOLD_MS, Math.min(MAX_IDLE_THRESHOLD_MS, idleThresholdMs));
    }

    public synchronized boolean isRequireMiningTool() {
        return requireMiningTool;
    }

    public synchronized void setRequireMiningTool(boolean requireMiningTool) {
        this.requireMiningTool = requireMiningTool;
    }

    public synchronized boolean isHypixelMode() {
        return hypixelMode;
    }

    public synchronized void setHypixelMode(boolean hypixelMode) {
        this.hypixelMode = hypixelMode;
    }

    public synchronized boolean isCountMiningSpread() {
        return countMiningSpread;
    }

    public synchronized void setCountMiningSpread(boolean countMiningSpread) {
        this.countMiningSpread = countMiningSpread;
    }
}
