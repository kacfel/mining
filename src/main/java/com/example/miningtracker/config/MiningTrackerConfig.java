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

    // Ability cooldown modifiers (Drill + Sky Mall)
    private int drillAbilityCooldownPct = 10;
    private boolean skyMallCooldownEnabled = true;
    private boolean additiveCooldownStacking = false;
    private int pickobulusBaseCooldownSec = 50;

    // HUD visibility toggles
    private boolean showSession = true;
    private boolean showBph = true;
    private boolean showTotal = true;
    private boolean showMiningSpeed = true;
    private boolean showMiningFortune = true;
    private boolean showPristine = true;
    private boolean showSubFortunes = true;
    private boolean showSpread = true;
    private boolean showDrillInfo = true;
    private boolean showPowders = true;
    private boolean showSackGemstones = true;
    private boolean showAbility = true;
    private boolean showHeatCold = true;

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
        drillAbilityCooldownPct = Math.max(0, Math.min(35, drillAbilityCooldownPct));
        pickobulusBaseCooldownSec = Math.max(40, Math.min(60, pickobulusBaseCooldownSec));
    }

    public synchronized boolean isHudEnabled() { return hudEnabled; }
    public synchronized void setHudEnabled(boolean hudEnabled) { this.hudEnabled = hudEnabled; }

    public synchronized int getHudX() { return hudX; }
    public synchronized void setHudX(int hudX) { this.hudX = Math.max(0, Math.min(3840, hudX)); }

    public synchronized int getHudY() { return hudY; }
    public synchronized void setHudY(int hudY) { this.hudY = Math.max(0, Math.min(2160, hudY)); }

    public synchronized float getHudScale() { return hudScale; }
    public synchronized void setHudScale(float hudScale) { this.hudScale = Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, hudScale)); }

    public synchronized boolean isTextShadow() { return textShadow; }
    public synchronized void setTextShadow(boolean textShadow) { this.textShadow = textShadow; }

    public synchronized boolean isDrawBackground() { return drawBackground; }
    public synchronized void setDrawBackground(boolean drawBackground) { this.drawBackground = drawBackground; }

    public synchronized boolean isCompactNumbers() { return compactNumbers; }
    public synchronized void setCompactNumbers(boolean compactNumbers) { this.compactNumbers = compactNumbers; }

    public synchronized int getIdleThresholdMs() { return idleThresholdMs; }
    public synchronized void setIdleThresholdMs(int idleThresholdMs) { this.idleThresholdMs = Math.max(MIN_IDLE_THRESHOLD_MS, Math.min(MAX_IDLE_THRESHOLD_MS, idleThresholdMs)); }

    public synchronized boolean isRequireMiningTool() { return requireMiningTool; }
    public synchronized void setRequireMiningTool(boolean requireMiningTool) { this.requireMiningTool = requireMiningTool; }

    public synchronized boolean isHypixelMode() { return hypixelMode; }
    public synchronized void setHypixelMode(boolean hypixelMode) { this.hypixelMode = hypixelMode; }

    public synchronized boolean isCountMiningSpread() { return countMiningSpread; }
    public synchronized void setCountMiningSpread(boolean countMiningSpread) { this.countMiningSpread = countMiningSpread; }

    public synchronized int getDrillAbilityCooldownPct() { return drillAbilityCooldownPct; }
    public synchronized void setDrillAbilityCooldownPct(int pct) { this.drillAbilityCooldownPct = Math.max(0, Math.min(35, pct)); }

    public synchronized boolean isSkyMallCooldownEnabled() { return skyMallCooldownEnabled; }
    public synchronized void setSkyMallCooldownEnabled(boolean enabled) { this.skyMallCooldownEnabled = enabled; }

    public synchronized boolean isAdditiveCooldownStacking() { return additiveCooldownStacking; }
    public synchronized void setAdditiveCooldownStacking(boolean additive) { this.additiveCooldownStacking = additive; }

    public synchronized int getPickobulusBaseCooldownSec() { return pickobulusBaseCooldownSec; }
    public synchronized void setPickobulusBaseCooldownSec(int sec) { this.pickobulusBaseCooldownSec = Math.max(40, Math.min(60, sec)); }

    public synchronized boolean isShowSession() { return showSession; }
    public synchronized void setShowSession(boolean showSession) { this.showSession = showSession; }

    public synchronized boolean isShowBph() { return showBph; }
    public synchronized void setShowBph(boolean showBph) { this.showBph = showBph; }

    public synchronized boolean isShowTotal() { return showTotal; }
    public synchronized void setShowTotal(boolean showTotal) { this.showTotal = showTotal; }

    public synchronized boolean isShowMiningSpeed() { return showMiningSpeed; }
    public synchronized void setShowMiningSpeed(boolean showMiningSpeed) { this.showMiningSpeed = showMiningSpeed; }

    public synchronized boolean isShowMiningFortune() { return showMiningFortune; }
    public synchronized void setShowMiningFortune(boolean showMiningFortune) { this.showMiningFortune = showMiningFortune; }

    public synchronized boolean isShowPristine() { return showPristine; }
    public synchronized void setShowPristine(boolean showPristine) { this.showPristine = showPristine; }

    public synchronized boolean isShowSubFortunes() { return showSubFortunes; }
    public synchronized void setShowSubFortunes(boolean showSubFortunes) { this.showSubFortunes = showSubFortunes; }

    public synchronized boolean isShowSpread() { return showSpread; }
    public synchronized void setShowSpread(boolean showSpread) { this.showSpread = showSpread; }

    public synchronized boolean isShowDrillInfo() { return showDrillInfo; }
    public synchronized void setShowDrillInfo(boolean showDrillInfo) { this.showDrillInfo = showDrillInfo; }

    public synchronized boolean isShowPowders() { return showPowders; }
    public synchronized void setShowPowders(boolean showPowders) { this.showPowders = showPowders; }

    public synchronized boolean isShowSackGemstones() { return showSackGemstones; }
    public synchronized void setShowSackGemstones(boolean showSackGemstones) { this.showSackGemstones = showSackGemstones; }

    public synchronized boolean isShowAbility() { return showAbility; }
    public synchronized void setShowAbility(boolean showAbility) { this.showAbility = showAbility; }

    public synchronized boolean isShowHeatCold() { return showHeatCold; }
    public synchronized void setShowHeatCold(boolean showHeatCold) { this.showHeatCold = showHeatCold; }
}
